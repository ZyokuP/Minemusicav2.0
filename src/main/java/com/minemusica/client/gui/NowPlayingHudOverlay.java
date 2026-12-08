package com.minemusica.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class NowPlayingHudOverlay {

    private static final ItemStack DISC_ICON = new ItemStack(Items.MUSIC_DISC_CAT);
    private static String activeTitle = "";
    private static boolean showDisc = true;
    private static boolean showSubtitles = true;
    private static long startTimeMs = 0;
    private static final long DISC_DISPLAY_DURATION_MS = 8000;

    public static void triggerNowPlaying(String title, boolean discHud, boolean subtitles) {
        activeTitle = title;
        showDisc = discHud;
        showSubtitles = subtitles;
        startTimeMs = System.currentTimeMillis();
    }

    public static void updateVisibility(boolean discHud, boolean subtitles) {
        showDisc = discHud;
        showSubtitles = subtitles;
    }

    public static void clear() {
        activeTitle = "";
    }

    public static void render(GuiGraphics graphics) {
        if (activeTitle == null || activeTitle.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;

        Font font = mc.font;
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();

        long elapsed = System.currentTimeMillis() - startTimeMs;

        if (showDisc && elapsed < DISC_DISPLAY_DURATION_MS) {
            String header = "Ahora estas escuchando";
            int textW = Math.max(font.width(header), font.width(activeTitle));
            int boxW = textW + 40;
            int boxH = 30;
            int x = screenW - boxW - 12;
            int y = 12;

            graphics.fill(x, y, x + boxW, y + boxH, 0xCC12141A);
            graphics.fill(x, y, x + 2, y + boxH, 0xFF6366F1);

            PoseStack pose = graphics.pose();
            pose.pushPose();
            float angle = (elapsed * 0.12f) % 360f;
            pose.translate(x + 17, y + 15, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(angle));
            pose.translate(-8, -8, 0);
            graphics.renderItem(DISC_ICON, 0, 0);
            pose.popPose();

            graphics.drawString(font, header, x + 32, y + 5, 0xFFA1A1AA, false);
            graphics.drawString(font, activeTitle, x + 32, y + 16, 0xFFFFFFFF, true);
        }

        if (showSubtitles) {
            String sub = "♪ " + activeTitle;
            int subW = font.width(sub);
            int sx = (screenW - subW) / 2;
            int sy = screenH - 52;

            graphics.fill(sx - 6, sy - 2, sx + subW + 6, sy + 10, 0x88000000);
            graphics.drawString(font, sub, sx, sy, 0xFFE4E4E7, true);
        }
    }
}
