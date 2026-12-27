package dev.didar.serverprofiles.client.screen;

import dev.didar.serverprofiles.profile.Profile;
import dev.didar.serverprofiles.profile.ProfileRules;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Shared drawing helpers. Everything is drawn with fills, so no textures are created. */
final class Ui {
    static final int PANEL = 0xF0111823;
    static final int CARD = 0xFF1C2937;
    static final int CARD_HOVER = 0xFF273647;
    static final int BORDER = 0xFF33465A;
    static final int TEXT = 0xFFF0F4FA;
    static final int MUTED = 0xFF8695A8;
    static final int ACCENT = 0xFF70C6B3;
    static final int ERROR = 0xFFE58B86;
    static final int CARD_HEIGHT = 48;

    private Ui() {}

    static void rounded(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 2, y, x + w - 2, y + 1, color);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, color);
        g.fill(x, y + 2, x + w, y + h - 2, color);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, color);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
    }

    static int mix(int from, int to, float t) {
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = (from >>> shift) & 255;
            int b = (to >>> shift) & 255;
            result |= Math.round(a + (b - a) * t) << shift;
        }
        return result;
    }

    static void pixelArt(GuiGraphics g, Profile profile, int x, int y, int cell) {
        for (int i = 0; i < ProfileRules.PIXEL_COUNT; i++) {
            int index = profile.pixel(i);
            if (index == 0) continue;
            int px = x + (i % ProfileRules.GRID) * cell;
            int py = y + (i / ProfileRules.GRID) * cell;
            g.fill(px, py, px + cell, py + cell, 0xFF000000 | ProfileRules.PALETTE[index]);
        }
    }

    /** Width left for the description on a card of the given width. */
    static int descriptionWidth(int cardWidth) {
        return cardWidth - 38 - 34;
    }

    static List<FormattedCharSequence> wrap(Font font, String text, int width) {
        List<FormattedCharSequence> lines = font.split(Component.literal(text), width);
        return lines.size() > 3 ? List.copyOf(lines.subList(0, 3)) : lines;
    }

    static void card(GuiGraphics g, Font font, int x, int y, int w, PlayerSkin skin, String name,
                     Profile profile, List<FormattedCharSequence> description, Component mode,
                     String ping, int pingColor, float hover) {
        rounded(g, x, y, w, CARD_HEIGHT, mix(CARD, CARD_HOVER, hover));
        g.fill(x, y + 3, x + 3, y + CARD_HEIGHT - 3, 0xFF000000 | profile.accentColor());
        PlayerFaceRenderer.draw(g, skin, x + 8, y + 12, 24);
        pixelArt(g, profile, x + w - 30, y + 18, 2);

        int right = x + w - 6;
        int pingX = right - font.width(ping);
        g.drawString(font, ping, pingX, y + 5, pingColor, false);
        int modeX = pingX - 6 - font.width(mode);
        int nameLimit = modeX - (x + 38) - 4;
        if (nameLimit >= font.width(name)) {
            g.drawString(font, mode, modeX, y + 5, MUTED, false);
        } else {
            nameLimit = pingX - (x + 38) - 4; // narrow card: the name wins over the game mode
        }
        g.drawString(font, font.plainSubstrByWidth(name, Math.max(0, nameLimit)), x + 38, y + 5,
                0xFF000000 | profile.nameColor(), false);
        int lineY = y + 16;
        for (FormattedCharSequence line : description) {
            g.drawString(font, line, x + 38, lineY, 0xFF000000 | profile.descriptionColor(), false);
            lineY += 10;
        }
    }
}
