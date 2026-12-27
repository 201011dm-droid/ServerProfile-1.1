package dev.didar.serverprofiles.client.screen;

import dev.didar.serverprofiles.client.ClientProfileCache;
import dev.didar.serverprofiles.net.SaveResultPayload;
import dev.didar.serverprofiles.net.UpdateProfilePayload;
import dev.didar.serverprofiles.profile.Profile;
import dev.didar.serverprofiles.profile.ProfileRules;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.OptionalInt;

/** Editor for the local player's own profile. Designed to fit the smallest GUI size, 320x240. */
public final class ProfileEditorScreen extends Screen {
    private static final int W = 312;
    private static final int H = 236;
    private static final int CELL = 8;
    private static final int SWATCH = 12;
    private static final String[] TARGETS = {"name", "description", "accent"};

    // Editor state lives in fields so that it survives a window resize.
    private String description;
    private final int[] colors = new int[3];
    private final byte[] pixels;
    private int target;
    private int brush = 10;

    private EditBox descriptionBox;
    private EditBox hexBox;
    private Button saveButton;
    private final Button[] targetButtons = new Button[3];
    private boolean updatingHex;
    private boolean painting;
    private int paintValue;
    private int lastCellX, lastCellY;
    private int x, y;

    private Profile preview;
    private List<FormattedCharSequence> previewLines = List.of();

    private int awaitedSequence = -1;
    private long sentAt;
    private Component status = Component.empty();

    public ProfileEditorScreen() {
        super(Component.translatable("screen.serverprofiles.editor"));
        var player = net.minecraft.client.Minecraft.getInstance().player;
        Profile current = player == null ? null : ClientProfileCache.get(player.getUUID());
        if (current == null) current = Profile.empty();
        description = current.description();
        colors[0] = current.nameColor();
        colors[1] = current.descriptionColor();
        colors[2] = current.accentColor();
        pixels = current.pixels();
    }

    @Override
    protected void init() {
        x = (width - W) / 2;
        y = Math.max(2, (height - H) / 2);

        descriptionBox = new EditBox(font, x + 8, y + 20, W - 16, 16,
                Component.translatable("screen.serverprofiles.description"));
        descriptionBox.setMaxLength(ProfileRules.MAX_DESCRIPTION_UTF16);
        descriptionBox.setHint(Component.translatable("screen.serverprofiles.description"));
        descriptionBox.setValue(description);
        descriptionBox.setResponder(value -> {
            if (value.codePointCount(0, value.length()) > ProfileRules.MAX_DESCRIPTION) {
                descriptionBox.setValue(value.substring(0,
                        value.offsetByCodePoints(0, ProfileRules.MAX_DESCRIPTION)));
                return;
            }
            description = value;
            refreshPreview();
        });
        addRenderableWidget(descriptionBox);

        for (int i = 0; i < 3; i++) {
            int index = i;
            targetButtons[i] = addRenderableWidget(Button.builder(
                            Component.translatable("screen.serverprofiles.color." + TARGETS[i]),
                            button -> selectTarget(index))
                    .bounds(x + 146 + i * 53, y + 42, 52, 16).build());
        }

        hexBox = new EditBox(font, x + 146, y + 96, 90, 16, Component.literal("HEX / RGB"));
        hexBox.setMaxLength(13);
        hexBox.setResponder(value -> {
            if (updatingHex) return;
            OptionalInt parsed = ProfileRules.parseColor(value);
            if (parsed.isPresent()) applyColor(parsed.getAsInt());
        });
        addRenderableWidget(hexBox);

        addRenderableWidget(Button.builder(Component.translatable("screen.serverprofiles.clear"), button -> {
            java.util.Arrays.fill(pixels, (byte) 0);
            refreshPreview();
        }).bounds(x + 8, y + 140, 96, 16).build());

        saveButton = addRenderableWidget(Button.builder(Component.translatable("screen.serverprofiles.save"),
                button -> save()).bounds(x + 8, y + 212, 146, 20).build());
        saveButton.active = awaitedSequence < 0;
        addRenderableWidget(Button.builder(Component.translatable("screen.serverprofiles.back"),
                button -> minecraft.setScreen(new ProfilesScreen())).bounds(x + 158, y + 212, 146, 20).build());

        selectTarget(target);
        refreshPreview();
    }

    private void selectTarget(int index) {
        target = index;
        for (int i = 0; i < 3; i++) targetButtons[i].active = i != index;
        showHex();
    }

    private void showHex() {
        updatingHex = true;
        hexBox.setValue(ProfileRules.hex(colors[target]));
        updatingHex = false;
    }

    private void applyColor(int rgb) {
        colors[target] = target == 2 ? ProfileRules.readableAccentColor(rgb) : ProfileRules.readableTextColor(rgb);
        status = colors[target] == rgb ? Component.empty()
                : Component.translatable("screen.serverprofiles.color_adjusted");
        refreshPreview();
    }

    private Profile draft() {
        return new Profile(ProfileRules.sanitizeDescription(description), colors[0], colors[1], colors[2], pixels);
    }

    private void refreshPreview() {
        preview = draft();
        String text = preview.description().isEmpty()
                ? Component.translatable("screen.serverprofiles.no_description").getString()
                : preview.description();
        previewLines = Ui.wrap(font, text, Ui.descriptionWidth(W - 16));
    }

    private void save() {
        if (minecraft.getConnection() == null || !minecraft.getConnection().hasChannel(UpdateProfilePayload.TYPE)) {
            status = Component.translatable("screen.serverprofiles.no_server_mod");
            return;
        }
        awaitedSequence = ClientProfileCache.saveSequence() + 1;
        sentAt = Util.getMillis();
        saveButton.active = false;
        status = Component.translatable("screen.serverprofiles.saving");
        PacketDistributor.sendToServer(new UpdateProfilePayload(draft()));
    }

    @Override
    public void tick() {
        if (awaitedSequence < 0) return;
        if (ClientProfileCache.saveSequence() >= awaitedSequence) {
            int result = ClientProfileCache.saveStatus();
            awaitedSequence = -1;
            if (result == SaveResultPayload.OK) {
                minecraft.setScreen(new ProfilesScreen());
                return;
            }
            String key = result == SaveResultPayload.TOO_FAST ? "too_fast"
                    : result == SaveResultPayload.READ_ONLY ? "read_only" : "invalid";
            status = Component.translatable("screen.serverprofiles.error." + key);
            saveButton.active = true;
        } else if (Util.getMillis() - sentAt > 5000) {
            awaitedSequence = -1;
            status = Component.translatable("screen.serverprofiles.error.timeout");
            saveButton.active = true;
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        Ui.rounded(g, x - 1, y - 1, W + 2, H + 2, Ui.BORDER);
        Ui.rounded(g, x, y, W, H, Ui.PANEL);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawString(font, title, x + 8, y + 7, Ui.TEXT, false);
        String counter = description.codePointCount(0, description.length()) + "/" + ProfileRules.MAX_DESCRIPTION;
        g.drawString(font, counter, x + W - 8 - font.width(counter), y + 7, Ui.MUTED, false);

        // Pixel grid: plain fills, so it is never smoothed.
        for (int i = 0; i < ProfileRules.PIXEL_COUNT; i++) {
            int cx = i % ProfileRules.GRID, cy = i / ProfileRules.GRID;
            int color = pixels[i] != 0 ? 0xFF000000 | ProfileRules.PALETTE[pixels[i]]
                    : ((cx + cy) & 1) == 0 ? Ui.CARD : Ui.CARD_HOVER;
            g.fill(gridX() + cx * CELL, gridY() + cy * CELL,
                    gridX() + (cx + 1) * CELL, gridY() + (cy + 1) * CELL, color);
        }

        // Brush palette, index 0 is the eraser.
        for (int i = 0; i < ProfileRules.PALETTE.length; i++) {
            int sx = brushX(i), sy = brushY(i);
            if (i == brush) g.fill(sx - 1, sy - 1, sx + SWATCH, sy + SWATCH, Ui.TEXT);
            g.fill(sx, sy, sx + SWATCH - 1, sy + SWATCH - 1,
                    i == 0 ? Ui.CARD : 0xFF000000 | ProfileRules.PALETTE[i]);
            if (i == 0) g.drawString(font, "x", sx + 3, sy + 1, Ui.ERROR, false);
        }

        // Ready-made colours for the selected target.
        for (int i = 0; i < ProfileRules.TEXT_COLORS.length; i++) {
            int sx = colorX(i), sy = colorY(i);
            if (ProfileRules.TEXT_COLORS[i] == colors[target]) g.fill(sx - 1, sy - 1, sx + 17, sy + 13, Ui.TEXT);
            g.fill(sx, sy, sx + 16, sy + 12, 0xFF000000 | ProfileRules.TEXT_COLORS[i]);
        }
        g.fill(x + 242, y + 96, x + 304, y + 112, 0xFF000000 | colors[target]);

        int lineY = y + 118;
        for (FormattedCharSequence line : font.split(status, 158)) {
            g.drawString(font, line, x + 146, lineY, Ui.MUTED, false);
            lineY += 10;
        }

        if (minecraft.player != null && minecraft.getConnection() != null) {
            PlayerInfo info = minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID());
            if (info != null) {
                Ui.card(g, font, x + 8, y + 160, W - 16, info.getSkin(), info.getProfile().getName(), preview,
                        previewLines, info.getGameMode().getShortDisplayName(), info.getLatency() + " ms",
                        Ui.ACCENT, 0);
            }
        }
    }

    private int gridX() { return x + 8; }
    private int gridY() { return y + 42; }
    private int brushX(int i) { return x + 110 + (i % 2) * (SWATCH + 1); }
    private int brushY(int i) { return y + 42 + (i / 2) * SWATCH; }
    private int colorX(int i) { return x + 146 + (i % 6) * 27; }
    private int colorY(int i) { return y + 62 + (i / 6) * 16; }

    private static boolean inside(double mx, double my, int left, int top, int w, int h) {
        return mx >= left && mx < left + w && my >= top && my < top + h;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int size = ProfileRules.GRID * CELL;
        if ((button == 0 || button == 1) && inside(mouseX, mouseY, gridX(), gridY(), size, size)) {
            setFocused(null);
            painting = true;
            paintValue = button == 0 ? brush : 0;
            lastCellX = cell(mouseX, gridX());
            lastCellY = cell(mouseY, gridY());
            paintLine(lastCellX, lastCellY);
            return true;
        }
        if (button == 0) {
            for (int i = 0; i < ProfileRules.PALETTE.length; i++) {
                if (inside(mouseX, mouseY, brushX(i), brushY(i), SWATCH, SWATCH)) {
                    brush = i;
                    return true;
                }
            }
            for (int i = 0; i < ProfileRules.TEXT_COLORS.length; i++) {
                if (inside(mouseX, mouseY, colorX(i), colorY(i), 16, 12)) {
                    applyColor(ProfileRules.TEXT_COLORS[i]);
                    showHex();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static int cell(double mouse, int origin) {
        return Math.max(0, Math.min(ProfileRules.GRID - 1, (int) Math.floor((mouse - origin) / CELL)));
    }

    /** Fills every cell between the last and the new position, so fast drags leave no gaps. */
    private void paintLine(int toX, int toY) {
        int steps = Math.max(1, Math.max(Math.abs(toX - lastCellX), Math.abs(toY - lastCellY)));
        for (int i = 0; i <= steps; i++) {
            int cx = lastCellX + Math.round((toX - lastCellX) * (float) i / steps);
            int cy = lastCellY + Math.round((toY - lastCellY) * (float) i / steps);
            pixels[cy * ProfileRules.GRID + cx] = (byte) paintValue;
        }
        lastCellX = toX;
        lastCellY = toY;
        refreshPreview();
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (painting) {
            paintLine(cell(mouseX, gridX()), cell(mouseY, gridY()));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        painting = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
