package dev.didar.serverprofiles.net;

import dev.didar.serverprofiles.profile.Profile;
import dev.didar.serverprofiles.profile.ProfileRules;
import net.minecraft.network.FriendlyByteBuf;

/** Bounded wire format: every variable-length field has a hard maximum. */
final class ProfileCodecs {
    private ProfileCodecs() {}

    static void write(FriendlyByteBuf buf, Profile p) {
        buf.writeUtf(p.description(), ProfileRules.MAX_DESCRIPTION_UTF16);
        buf.writeInt(p.nameColor());
        buf.writeInt(p.descriptionColor());
        buf.writeInt(p.accentColor());
        buf.writeByteArray(p.pixels());
    }

    static Profile read(FriendlyByteBuf buf) {
        String description = buf.readUtf(ProfileRules.MAX_DESCRIPTION_UTF16);
        int name = buf.readInt();
        int text = buf.readInt();
        int accent = buf.readInt();
        byte[] pixels = buf.readByteArray(ProfileRules.PIXEL_COUNT);
        return new Profile(description, name, text, accent, pixels);
    }
}
