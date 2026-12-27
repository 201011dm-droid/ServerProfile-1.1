package dev.didar.serverprofiles.profile;

import java.util.Locale;
import java.util.OptionalInt;

/** Limits and validation shared by client (preview) and server (authority). */
public final class ProfileRules {
    public static final int MAX_DESCRIPTION = 100; // Unicode code points
    public static final int MAX_DESCRIPTION_UTF16 = MAX_DESCRIPTION * 2;
    public static final int GRID = 12;
    public static final int PIXEL_COUNT = GRID * GRID;

    public static final int DEFAULT_NAME_COLOR = 0xE1E6EB;
    public static final int DEFAULT_DESCRIPTION_COLOR = 0x9BAABD;
    public static final int DEFAULT_ACCENT_COLOR = 0x70C6B3;

    /** Pixel art palette; index 0 means "no pixel". */
    public static final int[] PALETTE = {
            0x000000,
            0x16161D, 0xF0F0F0, 0x8B93A1, 0xC0504D, 0xE08A4A, 0xE7C45A, 0x7FB86A,
            0x3F7F5F, 0x70C6B3, 0x5B9BD5, 0x3D5A9E, 0x8C6BC4, 0xD9829C, 0x8A5A3B, 0xE8BC98
    };

    /** Ready-made colours for name, description and accent. All pass the readability limits. */
    public static final int[] TEXT_COLORS = {
            0xE1E6EB, 0x9BAABD, 0x70C6B3, 0x7FB2E0, 0xA99BE0, 0xD99BC0,
            0xE59A93, 0xE5B07A, 0xE0CC80, 0x9DCB86, 0x80C8D0, 0xC9B8A0
    };

    private ProfileRules() {}

    public static String sanitizeDescription(String raw) {
        if (raw == null) return "";
        StringBuilder out = new StringBuilder();
        int count = 0;
        boolean pendingSpace = false;
        for (int i = 0; i < raw.length() && count < MAX_DESCRIPTION; ) {
            int cp = raw.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) {
                pendingSpace = count > 0;
                continue;
            }
            int type = Character.getType(cp);
            // '§' would inject Minecraft formatting; FORMAT includes text-direction overrides.
            if (cp == '§' || Character.isISOControl(cp) || type == Character.FORMAT
                    || type == Character.SURROGATE || type == Character.UNASSIGNED) continue;
            if (pendingSpace) {
                if (count + 1 >= MAX_DESCRIPTION) break;
                out.append(' ');
                count++;
                pendingSpace = false;
            }
            out.appendCodePoint(cp);
            count++;
        }
        return out.toString();
    }

    /** Softens neon colours and lifts dark ones so text stays readable on the dark cards. */
    public static int readableTextColor(int rgb) {
        return limit(rgb, 120);
    }

    public static int readableAccentColor(int rgb) {
        return limit(rgb, 70);
    }

    private static int limit(int rgb, int minLuma) {
        double r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        double max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        double saturation = max == 0 ? 0 : (max - min) / max;
        if (saturation > 0.7) {
            double k = 0.7 / saturation;
            r = max - (max - r) * k;
            g = max - (max - g) * k;
            b = max - (max - b) * k;
        }
        if (max > 235) {
            double k = 235 / max;
            r *= k;
            g *= k;
            b *= k;
        }
        double luma = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        if (luma < minLuma) {
            double t = (minLuma - luma) / (235 - luma);
            r += (235 - r) * t;
            g += (235 - g) * t;
            b += (235 - b) * t;
        }
        return ((int) Math.round(r) << 16) | ((int) Math.round(g) << 8) | (int) Math.round(b);
    }

    /** Accepts "#RRGGBB", "RRGGBB" or "r,g,b". */
    public static OptionalInt parseColor(String text) {
        if (text == null) return OptionalInt.empty();
        String value = text.trim();
        if (value.indexOf(',') >= 0) {
            String[] parts = value.split(",", -1);
            if (parts.length != 3) return OptionalInt.empty();
            int rgb = 0;
            for (String part : parts) {
                String p = part.trim();
                if (!p.matches("[0-9]{1,3}") || Integer.parseInt(p) > 255) return OptionalInt.empty();
                rgb = (rgb << 8) | Integer.parseInt(p);
            }
            return OptionalInt.of(rgb);
        }
        if (value.startsWith("#")) value = value.substring(1);
        if (!value.matches("[0-9a-fA-F]{6}")) return OptionalInt.empty();
        return OptionalInt.of(Integer.parseInt(value, 16));
    }

    public static String hex(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
    }

    public static boolean validPixels(byte[] pixels) {
        if (pixels == null || pixels.length != PIXEL_COUNT) return false;
        for (byte pixel : pixels) {
            if (pixel < 0 || pixel >= PALETTE.length) return false;
        }
        return true;
    }

    /** Returns the profile that may be stored, or null if the data must be rejected. */
    public static Profile validate(Profile input) {
        byte[] pixels = input.pixels();
        if (!validPixels(pixels)) return null;
        return new Profile(sanitizeDescription(input.description()),
                readableTextColor(input.nameColor() & 0xFFFFFF),
                readableTextColor(input.descriptionColor() & 0xFFFFFF),
                readableAccentColor(input.accentColor() & 0xFFFFFF),
                pixels);
    }
}
