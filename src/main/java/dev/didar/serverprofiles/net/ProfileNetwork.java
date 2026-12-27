package dev.didar.serverprofiles.net;

import dev.didar.serverprofiles.client.ClientProfileCache;
import dev.didar.serverprofiles.profile.Profile;
import dev.didar.serverprofiles.profile.ProfileRules;
import dev.didar.serverprofiles.server.ProfileServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ProfileNetwork {
    private ProfileNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        // Optional: a client with the mod can still join a server without it, and vice versa.
        PayloadRegistrar registrar = event.registrar("1").optional();
        // Handlers run on the main thread (registrar default). ClientProfileCache is plain Java,
        // so referencing it here does not load client classes on a dedicated server.
        registrar.playToServer(UpdateProfilePayload.TYPE, UpdateProfilePayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) ProfileServer.update(player, payload.profile());
        });
        registrar.playToClient(SyncProfilesPayload.TYPE, SyncProfilesPayload.CODEC, (payload, context) ->
                payload.entries().forEach(e -> {
                    // Never trust indexes from the network: a broken server must not crash rendering.
                    Profile safe = ProfileRules.validate(e.profile());
                    if (safe != null) ClientProfileCache.put(e.id(), safe);
                }));
        registrar.playToClient(RemoveProfilePayload.TYPE, RemoveProfilePayload.CODEC, (payload, context) ->
                ClientProfileCache.remove(payload.id()));
        registrar.playToClient(SaveResultPayload.TYPE, SaveResultPayload.CODEC, (payload, context) ->
                ClientProfileCache.saveResult(payload.status()));
    }
}
