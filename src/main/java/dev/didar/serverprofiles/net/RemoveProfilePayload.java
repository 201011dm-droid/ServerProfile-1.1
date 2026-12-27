package dev.didar.serverprofiles.net;

import dev.didar.serverprofiles.ServerProfiles;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** Server to client: a player left, drop the cached copy. The stored profile is kept. */
public record RemoveProfilePayload(UUID id) implements CustomPacketPayload {
    public static final Type<RemoveProfilePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ServerProfiles.MOD_ID, "remove_profile"));
    public static final StreamCodec<FriendlyByteBuf, RemoveProfilePayload> CODEC = StreamCodec.of(
            (buf, value) -> buf.writeUUID(value.id()),
            buf -> new RemoveProfilePayload(buf.readUUID()));

    @Override
    public Type<RemoveProfilePayload> type() {
        return TYPE;
    }
}
