package dev.didar.serverprofiles.net;

import dev.didar.serverprofiles.ServerProfiles;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server to client: answer to {@link UpdateProfilePayload}. */
public record SaveResultPayload(int status) implements CustomPacketPayload {
    public static final int OK = 0;
    public static final int TOO_FAST = 1;
    public static final int INVALID = 2;
    public static final int READ_ONLY = 3;

    public static final Type<SaveResultPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ServerProfiles.MOD_ID, "save_result"));
    public static final StreamCodec<FriendlyByteBuf, SaveResultPayload> CODEC = StreamCodec.of(
            (buf, value) -> buf.writeVarInt(value.status()),
            buf -> new SaveResultPayload(buf.readVarInt()));

    @Override
    public Type<SaveResultPayload> type() {
        return TYPE;
    }
}
