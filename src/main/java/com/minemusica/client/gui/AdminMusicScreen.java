package com.minemusica.client.gui;

import com.minemusica.api.MineMusicaAPI;
import com.minemusica.network.MineMusicaNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.network.PacketDistributor;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

public class AdminMusicScreen extends Screen {

    private final List<String> tracks;
    private float volume;
    private boolean showDiscHud;
    private boolean showSubtitles;
    private boolean loop = true;
    private String selectedTrack;

    private int panelX, panelY, panelW = 340, panelH = 220;

    public AdminMusicScreen(List<String> tracks, float volume, boolean showDiscHud, boolean showSubtitles, String currentTrack) {
        super(Component.literal("MineMusica - Panel de Administrador"));
        this.tracks = tracks;
        this.volume = volume;
        this.showDiscHud = showDiscHud;
        this.showSubtitles = showSubtitles;
        this.selectedTrack = currentTrack.isEmpty() && !tracks.isEmpty() ? tracks.get(0) : currentTrack;
    }

    @Override
    protected void init() {
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        int rightX = panelX + 195;

        this.addRenderableWidget(Button.builder(Component.literal("+ Importar Audio"), b -> openFileImporter())
                .bounds(panelX + 12, panelY + 32, 168, 20).build());

        int yOffset = panelY + 58;
        for (int i = 0; i < Math.min(tracks.size(), 6); i++) {
            String file = tracks.get(i);
            String title = MineMusicaAPI.formatTrackTitle(file);
            this.addRenderableWidget(Button.builder(Component.literal(title), b -> selectedTrack = file)
                    .bounds(panelX + 12, yOffset + (i * 22), 168, 20).build());
        }

        this.addRenderableWidget(Button.builder(Component.literal("▶ Reproducir a Todos"), b -> sendAction(MineMusicaNetwork.C2SAdminAction.ACTION_PLAY))
                .bounds(rightX, panelY + 32, 132, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("■ Detener Musica"), b -> sendAction(MineMusicaNetwork.C2SAdminAction.ACTION_STOP))
                .bounds(rightX, panelY + 56, 132, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Vol -"), b -> {
            volume = Math.max(0.0f, volume - 0.1f);
            sendAction(MineMusicaNetwork.C2SAdminAction.ACTION_UPDATE_SETTINGS);
        }).bounds(rightX, panelY + 90, 62, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Vol +"), b -> {
            volume = Math.min(1.0f, volume + 0.1f);
            sendAction(MineMusicaNetwork.C2SAdminAction.ACTION_UPDATE_SETTINGS);
        }).bounds(rightX + 70, panelY + 90, 62, 20).build());

        this.addRenderableWidget(Button.builder(getDiscLabel(), b -> {
            showDiscHud = !showDiscHud;
            b.setMessage(getDiscLabel());
            sendAction(MineMusicaNetwork.C2SAdminAction.ACTION_UPDATE_SETTINGS);
        }).bounds(rightX, panelY + 122, 132, 20).build());

        this.addRenderableWidget(Button.builder(getSubLabel(), b -> {
            showSubtitles = !showSubtitles;
            b.setMessage(getSubLabel());
            sendAction(MineMusicaNetwork.C2SAdminAction.ACTION_UPDATE_SETTINGS);
        }).bounds(rightX, panelY + 146, 132, 20).build());

        this.addRenderableWidget(Button.builder(getLoopLabel(), b -> {
            loop = !loop;
            b.setMessage(getLoopLabel());
        }).bounds(rightX, panelY + 170, 132, 20).build());
    }

    private Component getDiscLabel() {
        return Component.literal("Disco HUD: " + (showDiscHud ? "ON" : "OFF"));
    }

    private Component getSubLabel() {
        return Component.literal("Subtitulos: " + (showSubtitles ? "ON" : "OFF"));
    }

    private Component getLoopLabel() {
        return Component.literal("Bucle: " + (loop ? "ON" : "OFF"));
    }

    private void sendAction(int action) {
        MineMusicaNetwork.CHANNEL.send(
                new MineMusicaNetwork.C2SAdminAction(action, selectedTrack == null ? "" : selectedTrack, volume, showDiscHud, showSubtitles, loop),
                PacketDistributor.SERVER.noArg()
        );
    }

    private void openFileImporter() {
        new Thread(() -> {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                PointerBuffer filters = stack.mallocPointer(5);
                filters.put(stack.UTF8("*.mp3"));
                filters.put(stack.UTF8("*.wav"));
                filters.put(stack.UTF8("*.ogg"));
                filters.put(stack.UTF8("*.aiff"));
                filters.put(stack.UTF8("*.au"));
                filters.flip();

                String pathStr = TinyFileDialogs.tinyfd_openFileDialog(
                        "Seleccionar archivo de audio para MineMusica",
                        "",
                        filters,
                        "Archivos de Audio (*.mp3, *.wav, *.ogg, *.aiff)",
                        false
                );

                if (pathStr != null) {
                    uploadFileToServer(Path.of(pathStr));
                }
            }
        }, "MineMusica-FileChooser").start();
    }

    private void uploadFileToServer(Path file) {
        try {
            byte[] allBytes = Files.readAllBytes(file);
            int chunkSize = 24 * 1024;
            int total = (int) Math.ceil((double) allBytes.length / chunkSize);
            String name = file.getFileName().toString();
            for (int i = 0; i < total; i++) {
                int start = i * chunkSize;
                int len = Math.min(chunkSize, allBytes.length - start);
                byte[] chunk = Arrays.copyOfRange(allBytes, start, start + len);
                MineMusicaNetwork.CHANNEL.send(
                        new MineMusicaNetwork.C2SUploadChunk(name, i, total, chunk),
                        PacketDistributor.SERVER.noArg()
                );
            }
        } catch (IOException ignored) {}
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);

        graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xEE12141A);
        graphics.fill(panelX, panelY, panelX + panelW, panelY + 24, 0xFF1E222D);
        graphics.fill(panelX, panelY + 24, panelX + panelW, panelY + 25, 0xFF6366F1);

        graphics.drawString(this.font, "MineMusica  |  Panel de Control (Admin)", panelX + 12, panelY + 8, 0xFFFFFFFF, true);

        int volPct = Math.round(volume * 100);
        graphics.drawString(this.font, "Volumen: " + volPct + "%", panelX + 195, panelY + 80, 0xFFA1A1AA, false);

        String selTitle = selectedTrack == null || selectedTrack.isEmpty() ? "Ninguna" : MineMusicaAPI.formatTrackTitle(selectedTrack);
        graphics.drawString(this.font, "Seleccionada: " + selTitle, panelX + 12, panelY + panelH - 16, 0xFF818CF8, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
