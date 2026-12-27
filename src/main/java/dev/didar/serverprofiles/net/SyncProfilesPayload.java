package dev.didar.serverprofiles.net;

import dev.didar.serverprofiles.ServerProfiles;
import dev.didar.serverprofiles.profile.Profile;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Server to client: new or changed profiles, split into small batches. */
public record SyncProfilesPayload(List<Entry> entries) implements CustomPacketPayload {
    public static final int MAX_ENTRIES = 64;

    public record Entry(UUID id, Profile profile) {}

    public static final Type<SyncProfilesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ServerProfiles.MOD_ID, "sync_profiles"));
    public static final StreamCodec<FriendlyByteBuf, SyncProfilesPayload> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.entries().size());
                for (Entry entry : value.entries()) {
                    buf.writeUUID(entry.id());
                    ProfileCodecs.write(buf, entry.profile());
                }
            },
            buf -> {
                int size = buf.readVarInt();
                if (size < 0 || size > MAX_ENTRIES) throw new IllegalStateException("Bad profile batch: " + size);
                List<Entry> entries = new ArrayList<>(size);
                for (int i = 0; i < size; i++) {
                    UUID id = buf.readUUID();
                    entries.add(new Entry(id, ProfileCodecs.read(buf)));
                }
                return new SyncProfilesPayload(entries);
            });

    @Override
    public Type<SyncProfilesPayload> type() {
        return TYPE;
    }
}
