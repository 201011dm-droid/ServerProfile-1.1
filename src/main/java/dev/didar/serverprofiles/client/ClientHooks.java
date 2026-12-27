package dev.didar.serverprofiles.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.didar.serverprofiles.ServerProfiles;
import dev.didar.serverprofiles.client.screen.ProfilesScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.lwjgl.glfw.GLFW;

public final class ClientHooks {
    public static final KeyMapping OPEN_PROFILES = new KeyMapping(
            "key.serverprofiles.open",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_TAB,
            "key.categories.serverprofiles");

    private ClientHooks() {}

    @EventBusSubscriber(modid = ServerProfiles.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(OPEN_PROFILES);
        }
    }

    @EventBusSubscriber(modid = ServerProfiles.MOD_ID, value = Dist.CLIENT)
    public static final class GameBus {
        // Raw input events are used so that sharing TAB with the vanilla player list cannot swallow the press.
        @SubscribeEvent
        public static void onKey(InputEvent.Key event) {
            if (event.getAction() == GLFW.GLFW_PRESS
                    && OPEN_PROFILES.matches(event.getKey(), event.getScanCode())) open();
        }

        @SubscribeEvent
        public static void onMouse(InputEvent.MouseButton.Post event) {
            if (event.getAction() == GLFW.GLFW_PRESS && OPEN_PROFILES.matchesMouse(event.getButton())) open();
        }

        /** Hides the vanilla list without touching the player's key settings. */
        @SubscribeEvent
        public static void hideVanillaList(RenderGuiLayerEvent.Pre event) {
            if (event.getName().equals(VanillaGuiLayers.TAB_LIST)
                    && Minecraft.getInstance().options.keyPlayerList.getKey().equals(OPEN_PROFILES.getKey())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onDisconnect(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientProfileCache.clear();
        }

        private static void open() {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.screen == null && minecraft.level != null) minecraft.setScreen(new ProfilesScreen());
        }
    }
}
