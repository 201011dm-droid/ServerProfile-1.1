package dev.didar.serverprofiles.server;

import com.mojang.logging.LogUtils;
import dev.didar.serverprofiles.net.RemoveProfilePayload;
import dev.didar.serverprofiles.net.SaveResultPayload;
import dev.didar.serverprofiles.net.SyncProfilesPayload;
import dev.didar.serverprofiles.profile.Profile;
import dev.didar.serverprofiles.profile.ProfileRules;
import dev.didar.serverprofiles.profile.ProfileStore;
import dev.didar.serverprofiles.profile.RateLimiter;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Server logic: dedicated, LAN and single-player (integrated) servers all use it. */
public final class ProfileServer {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int SAVE_INTERVAL_TICKS = 100;
    private static final RateLimiter LIMITER = new RateLimiter(1000);
    private static ProfileStore store;

    private ProfileServer() {}

    public static void register(IEventBus bus) {
        bus.addListener(ProfileServer::onStarting);
        bus.addListener(ProfileServer::onStopping);
        bus.addListener(ProfileServer::onStopped);
        bus.addListener(ProfileServer::onTick);
        bus.addListener(ProfileServer::onLogin);
        bus.addListener(ProfileServer::onLogout);
    }

    private static void onStarting(ServerStartingEvent event) {
        Path file = event.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("serverprofiles").resolve("profiles.json");
        store = new ProfileStore(file, LOGGER::warn);
        store.load();
    }

    private static void onStopping(ServerStoppingEvent event) {
        if (store != null) store.saveIfDirty();
    }

    private static void onStopped(ServerStoppedEvent event) {
        // Single-player can open another world in the same JVM.
        if (store != null) store.saveIfDirty();
        store = null;
        LIMITER.clear();
    }

    private static void onTick(ServerTickEvent.Post event) {
        if (store != null && event.getServer().getTickCount() % SAVE_INTERVAL_TICKS == 0) store.saveIfDirty();
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (store == null || !(event.getEntity() instanceof ServerPlayer joined)) return;
        MinecraftServer server = joined.getServer();

        List<SyncProfilesPayload.Entry> batch = new ArrayList<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Profile profile = store.get(player.getUUID());
            if (profile == null) continue;
            batch.add(new SyncProfilesPayload.Entry(player.getUUID(), profile));
            if (batch.size() == SyncProfilesPayload.MAX_ENTRIES) {
                send(joined, new SyncProfilesPayload(List.copyOf(batch)));
                batch.clear();
            }
        }
        if (!batch.isEmpty()) send(joined, new SyncProfilesPayload(List.copyOf(batch)));

        Profile own = store.get(joined.getUUID());
        if (own != null) {
            SyncProfilesPayload update = single(joined, own);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player != joined) send(player, update);
            }
        }
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer left)) return;
        LIMITER.forget(left.getUUID());
        RemoveProfilePayload remove = new RemoveProfilePayload(left.getUUID());
        for (ServerPlayer player : left.getServer().getPlayerList().getPlayers()) {
            if (player != left) send(player, remove);
        }
    }

    public static void update(ServerPlayer sender, Profile requested) {
        if (store == null || !store.isWritable()) {
            send(sender, new SaveResultPayload(SaveResultPayload.READ_ONLY));
            return;
        }
        if (!LIMITER.tryAcquire(sender.getUUID(), System.nanoTime() / 1_000_000)) {
            send(sender, new SaveResultPayload(SaveResultPayload.TOO_FAST));
            return;
        }
        Profile profile = ProfileRules.validate(requested);
        if (profile == null) {
            send(sender, new SaveResultPayload(SaveResultPayload.INVALID));
            return;
        }
        if (!profile.equals(store.get(sender.getUUID()))) {
            store.put(sender.getUUID(), profile);
            SyncProfilesPayload update = single(sender, profile);
            for (ServerPlayer player : sender.getServer().getPlayerList().getPlayers()) send(player, update);
        }
        send(sender, new SaveResultPayload(SaveResultPayload.OK));
    }

    private static SyncProfilesPayload single(ServerPlayer owner, Profile profile) {
        return new SyncProfilesPayload(List.of(new SyncProfilesPayload.Entry(owner.getUUID(), profile)));
    }

    /** Players without the mod are silently skipped. */
    private static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection.hasChannel(payload.type())) PacketDistributor.sendToPlayer(player, payload);
    }
}
