package dev.didar.serverprofiles.net;

import dev.didar.serverprofiles.ServerProfiles;
import dev.didar.serverprofiles.profile.Profile;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server. Carries no UUID: the server always edits the sender's own profile. */
public record UpdateProfilePayload(Profile profile) implements CustomPacketPayload {
    public static final Type<UpdateProfilePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ServerProfiles.MOD_ID, "update_profile"));
    public static final StreamCodec<FriendlyByteBuf, UpdateProfilePayload> CODEC = StreamCodec.of(
            (buf, value) -> ProfileCodecs.write(buf, value.profile()),
            buf -> new UpdateProfilePayload(ProfileCodecs.read(buf)));

    @Override
    public Type<UpdateProfilePayload> type() {
        return TYPE;
    }
}
