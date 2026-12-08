package com.minemusica.client.gui;

import com.minemusica.client.ClientImageManager;
import com.minemusica.config.HudConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class NowPlayingHudOverlay {

    private static HudConfig activeConfig = new HudConfig();
    private static String activeTitle = "";
    private static long startTimeMs = 0;

    public static void updateConfig(HudConfig cfg) {
        if (cfg != null) {
            activeConfig = cfg.copy();
        }
    }

    public static void triggerNowPlaying(String title) {
        activeTitle = title;
        startTimeMs = System.currentTimeMillis();
    }

    public static void clear() {
        activeTitle = "";
    }

    public static void render(GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        // Evitar duplicar la HUD mientras el admin esta usando el Editor Visual (Canva)
        if (mc.screen instanceof AdminMusicScreen adminScreen && adminScreen.isEditingCanvas()) {
            return;
        }
        if (!activeConfig.showHud || activeTitle == null || activeTitle.isEmpty()) return;
        if (mc.options.hideGui) return;

        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();

        int scaledW = getScaledWidth(activeConfig, activeTitle);
        int scaledH = getScaledHeight(activeConfig);

        int x = Math.round((screenW - scaledW) * clamp(activeConfig.posX, 0f, 1f));
        int y = Math.round((screenH - scaledH) * clamp(activeConfig.posY, 0f, 1f));

        renderHudCard(graphics, x, y, activeConfig, activeTitle, System.currentTimeMillis() - startTimeMs, false);
    }

    public static int getBaseWidth(HudConfig cfg, String title) {
        Font font = Minecraft.getInstance().font;
        String header = cfg.headerText == null ? "" : cfg.headerText;
        int textW = Math.max(font.width(header), font.width(title == null ? "" : title));
        return Math.max(124, textW + 44);
    }

    public static int getBaseHeight() {
        return 30;
    }

    public static int getScaledWidth(HudConfig cfg, String title) {
        return Math.round(getBaseWidth(cfg, title) * clamp(cfg.scale, 0.5f, 2.0f));
    }

    public static int getScaledHeight(HudConfig cfg) {
        return Math.round(getBaseHeight() * clamp(cfg.scale, 0.5f, 2.0f));
    }

    public static void renderHudCard(GuiGraphics graphics, int x, int y, HudConfig cfg, String title, long elapsedMs, boolean showSelectionBox) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        float sc = clamp(cfg.scale, 0.5f, 2.0f);

        int boxW = getBaseWidth(cfg, title);
        int boxH = getBaseHeight();

        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(sc, sc, 1.0f);

        // Fondo y linea de acento personalizable
        graphics.fill(0, 0, boxW, boxH, cfg.bgColor);
        graphics.fill(0, 0, 3, boxH, cfg.accentColor);

        // Icono (Imagen PNG o Item de Minecraft)
        pose.pushPose();
        pose.translate(18, 15, 0);
        if (cfg.spinIcon) {
            float angle = (elapsedMs * 0.12f) % 360f;
            pose.mulPose(Axis.ZP.rotationDegrees(angle));
        }
        pose.translate(-8, -8, 0);

        ResourceLocation customTex = (cfg.useCustomImage && cfg.customImageName != null && !cfg.customImageName.isEmpty())
                ? ClientImageManager.getTexture(cfg.customImageName)
                : null;

        if (customTex != null) {
            graphics.blit(customTex, 0, 0, 0, 0, 16, 16, 16, 16);
        } else {
            graphics.renderItem(resolveItem(cfg.itemId), 0, 0);
        }
        pose.popPose();

        // Textos
        String header = cfg.headerText == null ? "" : cfg.headerText;
        graphics.drawString(font, header, 34, 5, cfg.headerColor, false);
        graphics.drawString(font, title == null ? "" : title, 34, 16, cfg.titleColor, true);

        // Borde de seleccion estilo Canva cuando se edita
        if (showSelectionBox) {
            int border = 0xFF38BDF8;
            graphics.fill(-1, -1, boxW + 1, 0, border);
            graphics.fill(-1, boxH, boxW + 1, boxH + 1, border);
            graphics.fill(-1, -1, 0, boxH + 1, border);
            graphics.fill(boxW, -1, boxW + 1, boxH + 1, border);
            // Esquinas de seleccion tipo Canva
            graphics.fill(-2, -2, 2, 2, 0xFFFFFFFF);
            graphics.fill(boxW - 2, -2, boxW + 2, 2, 0xFFFFFFFF);
            graphics.fill(-2, boxH - 2, 2, boxH + 2, 0xFFFFFFFF);
            graphics.fill(boxW - 2, boxH - 2, boxW + 2, boxH + 2, 0xFFFFFFFF);
        }

        pose.popPose();
    }

    public static ItemStack resolveItem(String itemId) {
        try {
            ResourceLocation rl = ResourceLocation.tryParse(itemId);
            if (rl != null) {
                Item item = BuiltInRegistries.ITEM.get(rl);
                if (item != Items.AIR) {
                    return new ItemStack(item);
                }
            }
        } catch (Exception ignored) {}
        return new ItemStack(Items.MUSIC_DISC_CAT);
    }

    private static float clamp(float val, float min, float max) {
        return Math.max(min, Math.min(max, val));
    }
}
