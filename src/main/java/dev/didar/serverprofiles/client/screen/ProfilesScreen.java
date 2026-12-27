package dev.didar.serverprofiles.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.didar.serverprofiles.client.ClientHooks;
import dev.didar.serverprofiles.client.ClientProfileCache;
import dev.didar.serverprofiles.net.UpdateProfilePayload;
import dev.didar.serverprofiles.profile.Profile;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class ProfilesScreen extends Screen {
    private static final int ROW = Ui.CARD_HEIGHT + 4;

    /** Precomputed per player so that nothing is filtered or wrapped every frame. */
    private record Row(PlayerInfo info, Profile profile, String name, String searchText,
                       List<FormattedCharSequence> description) {}

    private final Map<UUID, Float> hover = new HashMap<>();
    private List<Row> rows = List.of();
    private List<Row> shown = List.of();
    private EditBox search;
    private String query = "";
    private int panelX, panelY, panelW, panelH;
    private int listTop, listBottom;
    private double scroll, scrollTarget;
    private int revision = -1;
    private int ticks;
    private long openedAt, lastFrame;
    private boolean openKeyReleased;

    public ProfilesScreen() {
        super(Component.translatable("screen.serverprofiles.title"));
    }

    @Override
    protected void init() {
        panelW = Math.min(360, width - 16);
        panelH = height - 16;
        panelX = (width - panelW) / 2;
        panelY = 8;
        listTop = panelY + 46;
        listBottom = panelY + panelH - 16;

        search = new EditBox(font, panelX + 10, panelY + 22, panelW - 126, 18,
                Component.translatable("screen.serverprofiles.search"));
        search.setHint(Component.translatable("screen.serverprofiles.search_hint"));
        search.setMaxLength(64);
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            scroll = scrollTarget = 0;
            filter();
        });
        addRenderableWidget(search);

        Button edit = Button.builder(Component.translatable("screen.serverprofiles.my_profile"),
                        button -> minecraft.setScreen(new ProfileEditorScreen()))
                .bounds(panelX + panelW - 110, panelY + 21, 100, 20).build();
        if (!serverSupportsProfiles()) {
            edit.active = false;
            edit.setTooltip(Tooltip.create(Component.translatable("screen.serverprofiles.no_server_mod")));
        }
        addRenderableWidget(edit);

        if (openedAt == 0) {
            openedAt = Util.getMillis();
            var key = ClientHooks.OPEN_PROFILES.getKey();
            openKeyReleased = key.getType() != InputConstants.Type.KEYSYM
                    || !InputConstants.isKeyDown(minecraft.getWindow().getWindow(), key.getValue());
        }
        rebuild();
    }

    private boolean serverSupportsProfiles() {
        return minecraft.getConnection() != null && minecraft.getConnection().hasChannel(UpdateProfilePayload.TYPE);
    }

    private void rebuild() {
        revision = ClientProfileCache.revision();
        if (minecraft.getConnection() == null) {
            rows = shown = List.of();
            return;
        }
        int descriptionWidth = Ui.descriptionWidth(panelW - 24);
        List<Row> result = new ArrayList<>();
        for (PlayerInfo info : minecraft.getConnection().getListedOnlinePlayers()) {
            String name = info.getProfile().getName();
            Profile profile = ClientProfileCache.get(info.getProfile().getId());
            if (profile == null) profile = Profile.empty();
            // Team suffix descriptions from 1.0.0 still work until the player writes their own.
            String text = profile.description();
            PlayerTeam team = info.getTeam();
            if (text.isEmpty() && team != null) text = team.getPlayerSuffix().getString().trim();
            if (text.isEmpty()) text = Component.translatable("screen.serverprofiles.no_description").getString();
            result.add(new Row(info, profile, name, (name + '\n' + text).toLowerCase(Locale.ROOT),
                    Ui.wrap(font, text, descriptionWidth)));
        }
        result.sort(Comparator.comparing(row -> row.name().toLowerCase(Locale.ROOT)));
        rows = result;
        hover.keySet().retainAll(result.stream().map(row -> row.info().getProfile().getId()).toList());
        filter();
    }

    private void filter() {
        String needle = query.toLowerCase(Locale.ROOT).trim();
        shown = needle.isEmpty() ? rows : rows.stream().filter(row -> row.searchText().contains(needle)).toList();
    }

    @Override
    public void tick() {
        // Profile changes apply at once; joins, leaves and team changes within half a second.
        if (++ticks % 10 == 0 || revision != ClientProfileCache.revision()) rebuild();
    }

    /** Vanilla blur and dimming first, then the panel: everything after this stays sharp. */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        Ui.rounded(g, panelX - 1, panelY - 1, panelW + 2, panelH + 2, Ui.BORDER);
        Ui.rounded(g, panelX, panelY, panelW, panelH, Ui.PANEL);
        g.fill(panelX + 10, panelY, panelX + 46, panelY + 2, Ui.ACCENT);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick); // background (once) and widgets

        long now = Util.getMillis();
        float step = lastFrame == 0 ? 1 : Math.min(1, (now - lastFrame) / 80f);
        lastFrame = now;

        g.drawString(font, title, panelX + 10, panelY + 8, Ui.TEXT, false);
        Component online = Component.translatable("screen.serverprofiles.online", rows.size());
        g.drawString(font, online, panelX + panelW - 10 - font.width(online), panelY + 8, Ui.MUTED, false);

        int viewHeight = listBottom - listTop;
        int maxScroll = Math.max(0, shown.size() * ROW - 4 - viewHeight);
        scrollTarget = Math.max(0, Math.min(scrollTarget, maxScroll));
        scroll += (scrollTarget - scroll) * step;
        float appear = Math.min(1, (now - openedAt) / 150f);
        int slide = Math.round((1 - appear) * (1 - appear) * 10);

        g.enableScissor(panelX + 10, listTop, panelX + panelW - 8, listBottom);
        int first = Math.max(0, (int) scroll / ROW);
        for (int i = first; i < shown.size(); i++) {
            int y = listTop + i * ROW - (int) Math.round(scroll);
            if (y >= listBottom) break;
            Row row = shown.get(i);
            boolean over = mouseX >= panelX + 12 && mouseX < panelX + panelW - 12
                    && mouseY >= Math.max(y, listTop) && mouseY < Math.min(y + Ui.CARD_HEIGHT, listBottom);
            UUID id = row.info().getProfile().getId();
            float level = hover.getOrDefault(id, 0f);
            level += ((over ? 1 : 0) - level) * step;
            hover.put(id, level);

            int ping = row.info().getLatency();
            int pingColor = ping < 100 ? Ui.ACCENT : ping < 220 ? 0xFFE7C47A : Ui.ERROR;
            Ui.card(g, font, panelX + 12 + slide, y, panelW - 24, row.info().getSkin(), row.name(),
                    row.profile(), row.description(), row.info().getGameMode().getShortDisplayName(),
                    ping + " ms", pingColor, level);
        }
        g.disableScissor();

        if (maxScroll > 0) {
            int bar = Math.max(12, viewHeight * viewHeight / (viewHeight + maxScroll));
            int barY = listTop + (int) ((viewHeight - bar) * scroll / maxScroll);
            g.fill(panelX + panelW - 7, barY, panelX + panelW - 5, barY + bar, Ui.BORDER);
        }
        if (shown.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("screen.serverprofiles.not_found"),
                    width / 2, listTop + 24, Ui.MUTED);
        }
        g.drawCenteredString(font, Component.translatable("screen.serverprofiles.close_hint",
                ClientHooks.OPEN_PROFILES.getTranslatedKeyMessage()), width / 2, panelY + panelH - 11, Ui.MUTED);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scrollTarget -= verticalAmount * ROW / 2;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Checked before super: TAB would otherwise just move the keyboard focus.
        // If the key was rebound to a printable one, it must still be typable in the search box.
        boolean typing = search.isFocused() && keyCode < 256;
        if (!typing && ClientHooks.OPEN_PROFILES.matches(keyCode, scanCode)) {
            if (openKeyReleased) onClose(); // ignore key repeat while the opening press is held
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (ClientHooks.OPEN_PROFILES.matches(keyCode, scanCode)) openKeyReleased = true;
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (ClientHooks.OPEN_PROFILES.matchesMouse(button)) {
            onClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
