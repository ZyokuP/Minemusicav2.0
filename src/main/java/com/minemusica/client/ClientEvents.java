package com.minemusica.client;

import com.minemusica.MineMusicaMod;
import com.minemusica.client.gui.NowPlayingHudOverlay;
import com.minemusica.network.MineMusicaNetwork;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = MineMusicaMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ClientEvents {

    public static final KeyMapping OPEN_HUD_KEY = new KeyMapping(
            "key.minemusica.open_hud",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_M,
            "key.categories.minemusica"
    );

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN_HUD_KEY);
    }

    @Mod.EventBusSubscriber(modid = MineMusicaMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static class ForgeClientEvents {
        @SubscribeEvent
        public static void onKeyInput(InputEvent.Key event) {
            if (OPEN_HUD_KEY.consumeClick() && Minecraft.getInstance().player != null) {
                // Yield default 'M' key to MineHub when MineHub is installed (unless user rebound MineMusic to another key!)
                if (ModList.get().isLoaded("minehub") && OPEN_HUD_KEY.getKey().getValue() == GLFW.GLFW_KEY_M) {
                    return;
                }
                MineMusicaNetwork.CHANNEL.send(
                        new MineMusicaNetwork.C2SAdminAction(MineMusicaNetwork.C2SAdminAction.ACTION_OPEN_REQUEST, "", "ALL", 0, true),
                        PacketDistributor.SERVER.noArg()
                );
            }
        }

        @SubscribeEvent
        public static void onRenderHud(CustomizeGuiOverlayEvent event) {
            NowPlayingHudOverlay.render(event.getGuiGraphics());
        }
    }
}
