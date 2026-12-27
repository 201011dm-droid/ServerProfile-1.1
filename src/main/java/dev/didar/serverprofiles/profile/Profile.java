package dev.didar.serverprofiles.profile;

import java.util.Arrays;

/** Immutable profile data. Pixel values are indexes into {@link ProfileRules#PALETTE}; 0 is transparent. */
public final class Profile {
    private final String description;
    private final int nameColor;
    private final int descriptionColor;
    private final int accentColor;
    private final byte[] pixels;

    public Profile(String description, int nameColor, int descriptionColor, int accentColor, byte[] pixels) {
        this.description = description;
        this.nameColor = nameColor;
        this.descriptionColor = descriptionColor;
        this.accentColor = accentColor;
        this.pixels = pixels.clone();
    }

    public static Profile empty() {
        return new Profile("", ProfileRules.DEFAULT_NAME_COLOR, ProfileRules.DEFAULT_DESCRIPTION_COLOR,
                ProfileRules.DEFAULT_ACCENT_COLOR, new byte[ProfileRules.PIXEL_COUNT]);
    }

    public String description() { return description; }
    public int nameColor() { return nameColor; }
    public int descriptionColor() { return descriptionColor; }
    public int accentColor() { return accentColor; }
    public byte[] pixels() { return pixels.clone(); }
    public int pixelCount() { return pixels.length; }
    public int pixel(int index) { return pixels[index]; }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Profile p && description.equals(p.description)
                && nameColor == p.nameColor && descriptionColor == p.descriptionColor
                && accentColor == p.accentColor && Arrays.equals(pixels, p.pixels);
    }

    @Override
    public int hashCode() {
        return 31 * java.util.Objects.hash(description, nameColor, descriptionColor, accentColor)
                + Arrays.hashCode(pixels);
    }
}
