package com.minemusica.client.gui;

import com.minemusica.api.MineMusicaAPI;
import com.minemusica.config.HudConfig;
import com.minemusica.network.MineMusicaNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.ModList;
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

    // Paleta visual estilo Canva (12 colores)
    private static final int[] SWATCH_COLORS = {
            0xFF6366F1, // Indigo
            0xFF3B82F6, // Azul
            0xFF06B6D4, // Cian
            0xFF22C55E, // Verde
            0xFFEAB308, // Amarillo
            0xFFF97316, // Naranja
            0xFFEF4444, // Rojo
            0xFFEC4899, // Rosa
            0xFFA855F7, // Morado
            0xFFFFFFFF, // Blanco
            0xFFA1A1AA, // Gris
            0xCC12141A  // Oscuro
    };

    // Selector visual de iconos clicables
    private static final String[] ICON_GRID = {
            "minecraft:music_disc_cat",
            "minecraft:music_disc_pigstep",
            "minecraft:music_disc_otherside",
            "minecraft:music_disc_creator",
            "minecraft:music_disc_relic",
            "minecraft:music_disc_5",
            "minecraft:nether_star",
            "minecraft:diamond",
            "minecraft:emerald",
            "minecraft:note_block",
            "minecraft:jukebox",
            "minecraft:amethyst_shard"
    };

    private final List<String> tracks;
    private final List<String> targetOptions;
    private int targetIndex = 0;
    private float volume;
    private boolean loop = true;
    private String selectedTrack;
    private final HudConfig hudConfig;

    // 0 = Panel Musica, 1 = Editor Visual estilo Canva
    private int activeTab = 0;
    // Sub-pestañas dentro de la barra lateral de Canva: 0 = Pos/Texto, 1 = Colores, 2 = Icono/PNG
    private int canvaToolTab = 0;
    // Objetivo de color activo: 0 = Linea, 1 = Texto Sup, 2 = Titulo, 3 = Fondo
    private int colorTarget = 0;

    private int panelX, panelY, panelW = 350, panelH = 225;
    private static final int SIDEBAR_W = 176;

    private EditBox headerTextBox;
    private EditBox itemIdBox;

    // Estado de arrastrar y soltar (Drag & Drop)
    private boolean draggingCard = false;
    private double dragOffsetX = 0;
    private double dragOffsetY = 0;
    private boolean snapCenterX = false;
    private boolean snapCenterY = false;

    public AdminMusicScreen(List<String> tracks, List<String> onlinePlayers, float volume, String currentTrack, HudConfig config) {
        super(Component.translatable("minemusic.gui.header"));
        this.tracks = tracks;
        this.targetOptions = new java.util.ArrayList<>();
        this.targetOptions.add("ALL");
        if (onlinePlayers != null) {
            this.targetOptions.addAll(onlinePlayers);
        }
        this.volume = volume;
        this.selectedTrack = currentTrack.isEmpty() && !tracks.isEmpty() ? tracks.get(0) : currentTrack;
        this.hudConfig = config != null ? config.copy() : new HudConfig();
    }

    private String getSelectedTarget() {
        if (targetOptions.isEmpty()) return "ALL";
        return targetOptions.get(targetIndex % targetOptions.size());
    }

    private String getTargetDisplayLabel() {
        String t = getSelectedTarget();
        return "ALL".equals(t) ? Component.translatable("minemusic.gui.target_all").getString() : Component.translatable("minemusic.gui.target_one", t).getString();
    }

    public boolean isEditingCanvas() {
        return activeTab == 1;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        if (activeTab == 0) {
            initMusicTab();
        } else {
            initCanvaSidebar();
        }
    }

    private void initMusicTab() {
        int rightX = panelX + 196;

        if (ModList.get().isLoaded("minehub")) {
            this.addRenderableWidget(Button.builder(Component.translatable("minemusic.gui.hub_btn"), b -> {
                if (this.minecraft != null && this.minecraft.player != null && this.minecraft.player.connection != null) {
                    this.minecraft.setScreen(null);
                    this.minecraft.player.connection.sendCommand("minehub");
                }
            }).bounds(panelX + panelW - 178, panelY + 4, 74, 16).build());
        }

        this.addRenderableWidget(Button.builder(Component.translatable("minemusic.gui.canva_btn"), b -> {
            activeTab = 1;
            init();
        }).bounds(panelX + panelW - 100, panelY + 4, 92, 16).build());

        this.addRenderableWidget(Button.builder(Component.translatable("minemusic.gui.import"), b -> openAudioImporter())
                .bounds(panelX + 12, panelY + 34, 174, 20).build());

        int yOffset = panelY + 60;
        for (int i = 0; i < Math.min(tracks.size(), 6); i++) {
            String file = tracks.get(i);
            String title = MineMusicaAPI.formatTrackTitle(file);
            this.addRenderableWidget(Button.builder(Component.literal(title), b -> selectedTrack = file)
                    .bounds(panelX + 12, yOffset + (i * 22), 174, 20).build());
        }

        // Selector de objetivo: Todos o un jugador especifico
        this.addRenderableWidget(Button.builder(Component.literal(getTargetDisplayLabel()), b -> {
            targetIndex = (targetIndex + 1) % targetOptions.size();
            b.setMessage(Component.literal(getTargetDisplayLabel()));
        }).bounds(rightX, panelY + 34, 142, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("minemusic.gui.play"), b -> sendAdminAction(MineMusicaNetwork.C2SAdminAction.ACTION_PLAY))
                .bounds(rightX, panelY + 58, 68, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("minemusic.gui.stop"), b -> sendAdminAction(MineMusicaNetwork.C2SAdminAction.ACTION_STOP))
                .bounds(rightX + 74, panelY + 58, 68, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Vol -"), b -> {
            volume = Math.round(Math.max(0.0f, volume - 0.1f) * 10f) / 10f;
            sendAdminAction(MineMusicaNetwork.C2SAdminAction.ACTION_VOLUME);
        }).bounds(rightX, panelY + 94, 68, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Vol +"), b -> {
            volume = Math.round(Math.min(1.0f, volume + 0.1f) * 10f) / 10f;
            sendAdminAction(MineMusicaNetwork.C2SAdminAction.ACTION_VOLUME);
        }).bounds(rightX + 74, panelY + 94, 68, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("HUD Jugadores: " + (hudConfig.showHud ? "ON" : "OFF")), b -> {
            hudConfig.showHud = !hudConfig.showHud;
            b.setMessage(Component.literal("HUD Jugadores: " + (hudConfig.showHud ? "ON" : "OFF")));
            syncHudToAll();
        }).bounds(rightX, panelY + 124, 142, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Bucle: " + (loop ? "ON" : "OFF")), b -> {
            loop = !loop;
            b.setMessage(Component.literal("Bucle: " + (loop ? "ON" : "OFF")));
        }).bounds(rightX, panelY + 148, 142, 20).build());
    }

    private void initCanvaSidebar() {
        // Barra superior del Sidebar Canva
        this.addRenderableWidget(Button.builder(Component.literal("← Musica"), b -> {
            activeTab = 0;
            init();
        }).bounds(8, 8, 72, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
            hudConfig.headerText = Component.translatable("minemusica.now_playing").getString();
            hudConfig.headerColor = 0xFFA1A1AA;
            hudConfig.titleColor = 0xFFFFFFFF;
            hudConfig.accentColor = 0xFF6366F1;
            hudConfig.bgColor = 0xCC12141A;
            hudConfig.itemId = "minecraft:music_disc_cat";
            hudConfig.useCustomImage = false;
            hudConfig.spinIcon = true;
            hudConfig.posX = 0.97f;
            hudConfig.posY = 0.04f;
            hudConfig.scale = 1.0f;
            syncHudToAll();
            init();
        }).bounds(86, 8, 82, 18).build());

        // 3 Pestañas de herramientas estilo Canva
        this.addRenderableWidget(Button.builder(Component.literal(canvaToolTab == 0 ? "[Pos]" : "Pos"), b -> {
            canvaToolTab = 0; init();
        }).bounds(8, 32, 50, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal(canvaToolTab == 1 ? "[Color]" : "Color"), b -> {
            canvaToolTab = 1; init();
        }).bounds(62, 32, 52, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal(canvaToolTab == 2 ? "[Icono]" : "Icono"), b -> {
            canvaToolTab = 2; init();
        }).bounds(118, 32, 50, 18).build());

        if (canvaToolTab == 0) {
            // Texto superior editable
            headerTextBox = new EditBox(this.font, 10, 70, 156, 18, Component.literal("Texto"));
            headerTextBox.setMaxLength(40);
            headerTextBox.setValue(hudConfig.headerText);
            headerTextBox.setResponder(val -> {
                hudConfig.headerText = val;
                syncHudToAll();
            });
            this.addRenderableWidget(headerTextBox);

            // Alineacion rapida (Esquinas + Centro)
            this.addRenderableWidget(Button.builder(Component.literal("↖"), b -> setPos(0.02f, 0.04f)).bounds(10, 106, 28, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal("⬆"), b -> setPos(0.50f, 0.04f)).bounds(42, 106, 28, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal("↗"), b -> setPos(0.98f, 0.04f)).bounds(74, 106, 28, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal("↙"), b -> setPos(0.02f, 0.94f)).bounds(106, 106, 28, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal("↘"), b -> setPos(0.98f, 0.94f)).bounds(138, 106, 28, 20).build());

            // Tamano / Escala (S / M / L)
            this.addRenderableWidget(Button.builder(Component.literal("Peq"), b -> setScale(0.8f)).bounds(10, 144, 48, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal("Med"), b -> setScale(1.0f)).bounds(64, 144, 48, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal("Gran"), b -> setScale(1.25f)).bounds(118, 144, 48, 20).build());

            // Mostrar/Ocultar HUD global
            this.addRenderableWidget(Button.builder(Component.literal("Visible: " + (hudConfig.showHud ? "SI" : "NO")), b -> {
                hudConfig.showHud = !hudConfig.showHud;
                b.setMessage(Component.literal("Visible: " + (hudConfig.showHud ? "SI" : "NO")));
                syncHudToAll();
            }).bounds(10, 174, 156, 20).build());

        } else if (canvaToolTab == 1) {
            // Selector de parte a colorear
            this.addRenderableWidget(Button.builder(Component.literal(colorTarget == 0 ? "• Linea" : "Linea"), b -> { colorTarget = 0; init(); }).bounds(10, 62, 76, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal(colorTarget == 1 ? "• Arriba" : "Arriba"), b -> { colorTarget = 1; init(); }).bounds(90, 62, 76, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal(colorTarget == 2 ? "• Titulo" : "Titulo"), b -> { colorTarget = 2; init(); }).bounds(10, 84, 76, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal(colorTarget == 3 ? "• Fondo" : "Fondo"), b -> { colorTarget = 3; init(); }).bounds(90, 84, 76, 18).build());
            // Los 12 cuadros de color se dibujan y cliquean en render() + mouseClicked()

        } else if (canvaToolTab == 2) {
            // Campo de ID de item libre
            itemIdBox = new EditBox(this.font, 10, 134, 156, 18, Component.literal("ID de Item"));
            itemIdBox.setMaxLength(64);
            itemIdBox.setValue(hudConfig.itemId);
            itemIdBox.setResponder(val -> {
                hudConfig.itemId = val;
                hudConfig.useCustomImage = false;
                syncHudToAll();
            });
            this.addRenderableWidget(itemIdBox);

            // Subir PNG
            this.addRenderableWidget(Button.builder(Component.literal("+ Subir Imagen PNG"), b -> openImageImporter())
                    .bounds(10, 158, 156, 20).build());

            // Girar + Usar PNG
            this.addRenderableWidget(Button.builder(Component.literal("Girar: " + (hudConfig.spinIcon ? "SI" : "NO")), b -> {
                hudConfig.spinIcon = !hudConfig.spinIcon;
                b.setMessage(Component.literal("Girar: " + (hudConfig.spinIcon ? "SI" : "NO")));
                syncHudToAll();
            }).bounds(10, 184, 76, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("PNG: " + (hudConfig.useCustomImage ? "SI" : "NO")), b -> {
                if (hudConfig.customImageName != null && !hudConfig.customImageName.isEmpty()) {
                    hudConfig.useCustomImage = !hudConfig.useCustomImage;
                    b.setMessage(Component.literal("PNG: " + (hudConfig.useCustomImage ? "SI" : "NO")));
                    syncHudToAll();
                }
            }).bounds(90, 184, 76, 20).build());
        }
    }

    private void setPos(float x, float y) {
        hudConfig.posX = x;
        hudConfig.posY = y;
        syncHudToAll();
    }

    private void setScale(float s) {
        hudConfig.scale = s;
        syncHudToAll();
    }

    private String getPreviewTitle() {
        return (selectedTrack == null || selectedTrack.isEmpty()) ? "Mi Cancion Epica" : MineMusicaAPI.formatTrackTitle(selectedTrack);
    }

    private int getCardX() {
        int cardW = NowPlayingHudOverlay.getScaledWidth(hudConfig, getPreviewTitle());
        return Math.round((this.width - cardW) * hudConfig.posX);
    }

    private int getCardY() {
        int cardH = NowPlayingHudOverlay.getScaledHeight(hudConfig);
        return Math.round((this.height - cardH) * hudConfig.posY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (activeTab == 1 && button == 0) {
            // 1. Verificar clic en paleta visual de colores (canvaToolTab == 1)
            if (canvaToolTab == 1) {
                for (int i = 0; i < SWATCH_COLORS.length; i++) {
                    int col = i % 4;
                    int row = i / 4;
                    int sx = 12 + col * 39;
                    int sy = 118 + row * 28;
                    if (mouseX >= sx && mouseX <= sx + 34 && mouseY >= sy && mouseY <= sy + 22) {
                        applySwatchColor(SWATCH_COLORS[i]);
                        return true;
                    }
                }
            }

            // 2. Verificar clic en cuadricula visual de iconos (canvaToolTab == 2)
            if (canvaToolTab == 2) {
                for (int i = 0; i < ICON_GRID.length; i++) {
                    int col = i % 4;
                    int row = i / 4;
                    int ix = 12 + col * 39;
                    int iy = 60 + row * 22;
                    if (mouseX >= ix && mouseX <= ix + 34 && mouseY >= iy && mouseY <= iy + 20) {
                        hudConfig.itemId = ICON_GRID[i];
                        hudConfig.useCustomImage = false;
                        if (itemIdBox != null) itemIdBox.setValue(hudConfig.itemId);
                        syncHudToAll();
                        return true;
                    }
                }
            }

            // 3. Verificar clic para arrastrar la tarjeta HUD en el lienzo
            if (mouseX > SIDEBAR_W) {
                int cx = getCardX();
                int cy = getCardY();
                int cw = NowPlayingHudOverlay.getScaledWidth(hudConfig, getPreviewTitle());
                int ch = NowPlayingHudOverlay.getScaledHeight(hudConfig);
                if (mouseX >= cx && mouseX <= cx + cw && mouseY >= cy && mouseY <= cy + ch) {
                    draggingCard = true;
                    dragOffsetX = mouseX - cx;
                    dragOffsetY = mouseY - cy;
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (activeTab == 1 && draggingCard && button == 0) {
            int cw = NowPlayingHudOverlay.getScaledWidth(hudConfig, getPreviewTitle());
            int ch = NowPlayingHudOverlay.getScaledHeight(hudConfig);

            double newX = mouseX - dragOffsetX;
            double newY = mouseY - dragOffsetY;

            float maxX = Math.max(1, this.width - cw);
            float maxY = Math.max(1, this.height - ch);

            float normX = (float) Math.max(0.0, Math.min(1.0, newX / maxX));
            float normY = (float) Math.max(0.0, Math.min(1.0, newY / maxY));

            // Iman suave al centro (estilo Canva)
            snapCenterX = Math.abs(normX - 0.5f) < 0.025f;
            snapCenterY = Math.abs(normY - 0.5f) < 0.025f;
            if (snapCenterX) normX = 0.5f;
            if (snapCenterY) normY = 0.5f;

            hudConfig.posX = normX;
            hudConfig.posY = normY;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingCard) {
            draggingCard = false;
            snapCenterX = false;
            snapCenterY = false;
            syncHudToAll();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void applySwatchColor(int color) {
        switch (colorTarget) {
            case 0 -> hudConfig.accentColor = color;
            case 1 -> hudConfig.headerColor = color;
            case 2 -> hudConfig.titleColor = color;
            case 3 -> hudConfig.bgColor = (color & 0x00FFFFFF) | 0xCC000000; // Mantiene transparencia elegante
        }
        syncHudToAll();
    }

    private void sendAdminAction(int action) {
        MineMusicaNetwork.CHANNEL.send(
                new MineMusicaNetwork.C2SAdminAction(action, selectedTrack == null ? "" : selectedTrack, getSelectedTarget(), volume, loop),
                PacketDistributor.SERVER.noArg()
        );
    }

    private void syncHudToAll() {
        MineMusicaNetwork.CHANNEL.send(
                new MineMusicaNetwork.C2SUpdateHudConfig(hudConfig.copy()),
                PacketDistributor.SERVER.noArg()
        );
    }

    private void openAudioImporter() {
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
                        "Seleccionar archivo de audio para MineMusica", "", filters,
                        "Archivos de Audio (*.mp3, *.wav, *.ogg, *.aiff)", false
                );
                if (pathStr != null) uploadAudio(Path.of(pathStr));
            }
        }, "MineMusica-AudioChooser").start();
    }

    private void openImageImporter() {
        new Thread(() -> {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                PointerBuffer filters = stack.mallocPointer(1);
                filters.put(stack.UTF8("*.png"));
                filters.flip();

                String pathStr = TinyFileDialogs.tinyfd_openFileDialog(
                        "Seleccionar imagen PNG para el icono de la HUD", "", filters,
                        "Imagenes PNG (*.png)", false
                );
                if (pathStr != null) uploadImage(Path.of(pathStr));
            }
        }, "MineMusica-ImageChooser").start();
    }

    private void uploadAudio(Path file) {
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
                        new MineMusicaNetwork.C2SUploadAudioChunk(name, i, total, chunk),
                        PacketDistributor.SERVER.noArg()
                );
            }
        } catch (IOException ignored) {}
    }

    private void uploadImage(Path file) {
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
                        new MineMusicaNetwork.C2SUploadImageChunk(name, i, total, chunk),
                        PacketDistributor.SERVER.noArg()
                );
            }
        } catch (IOException ignored) {}
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (activeTab == 0) {
            super.renderBackground(graphics, mouseX, mouseY, partialTick);
            graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xEE12141A);
            graphics.fill(panelX, panelY, panelX + panelW, panelY + 24, 0xFF1E222D);
            graphics.fill(panelX, panelY + 24, panelX + panelW, panelY + 25, hudConfig.accentColor);

            graphics.drawString(this.font, Component.translatable("minemusic.gui.header").getString(), panelX + 12, panelY + 8, 0xFFFFFFFF, true);

            int volPct = Math.round(volume * 100);
            graphics.drawString(this.font, "Volumen: " + volPct + "%", panelX + 196, panelY + 83, 0xFFA1A1AA, false);
            String selTitle = selectedTrack == null || selectedTrack.isEmpty() ? "Ninguna" : MineMusicaAPI.formatTrackTitle(selectedTrack);
            graphics.drawString(this.font, "Pista: " + selTitle, panelX + 12, panelY + panelH - 16, 0xFF818CF8, false);
        } else {
            // Modo Canva: Lienzo transparente sobre el juego real + Barra lateral izquierda limpia
            graphics.fill(0, 0, SIDEBAR_W, this.height, 0xE612141A);
            graphics.fill(SIDEBAR_W, 0, SIDEBAR_W + 1, this.height, 0xFF2E3440);

            if (canvaToolTab == 0) {
                graphics.drawString(this.font, "Texto superior:", 10, 58, 0xFFA1A1AA, false);
                graphics.drawString(this.font, "Alineacion rapida:", 10, 95, 0xFFA1A1AA, false);
                graphics.drawString(this.font, "Tamano HUD:", 10, 132, 0xFFA1A1AA, false);
                graphics.drawString(this.font, "Tip: Arrastra la tarjeta", 10, 202, 0xFF38BDF8, false);
                graphics.drawString(this.font, "con el mouse libremente.", 10, 213, 0xFF38BDF8, false);
            } else if (canvaToolTab == 1) {
                graphics.drawString(this.font, "Elige un color:", 10, 106, 0xFFA1A1AA, false);
                for (int i = 0; i < SWATCH_COLORS.length; i++) {
                    int col = i % 4;
                    int row = i / 4;
                    int sx = 12 + col * 39;
                    int sy = 118 + row * 28;
                    graphics.fill(sx - 1, sy - 1, sx + 35, sy + 23, 0xFF2E3440);
                    graphics.fill(sx, sy, sx + 34, sy + 22, SWATCH_COLORS[i]);
                }
            } else if (canvaToolTab == 2) {
                graphics.drawString(this.font, "Haz clic en un icono:", 10, 50, 0xFFA1A1AA, false);
                for (int i = 0; i < ICON_GRID.length; i++) {
                    int col = i % 4;
                    int row = i / 4;
                    int ix = 12 + col * 39;
                    int iy = 60 + row * 22;
                    boolean selected = !hudConfig.useCustomImage && ICON_GRID[i].equals(hudConfig.itemId);
                    graphics.fill(ix, iy, ix + 34, iy + 20, selected ? 0xFF4F46E5 : 0xFF1E222D);
                    graphics.renderItem(NowPlayingHudOverlay.resolveItem(ICON_GRID[i]), ix + 9, iy + 2);
                }
                graphics.drawString(this.font, "O escribe ID:", 10, 125, 0xFFA1A1AA, false);
            }

            // Guias de centrado estilo Canva al arrastrar
            if (snapCenterX) {
                graphics.fill(this.width / 2, 0, this.width / 2 + 1, this.height, 0xAA38BDF8);
            }
            if (snapCenterY) {
                graphics.fill(SIDEBAR_W, this.height / 2, this.width, this.height / 2 + 1, 0xAA38BDF8);
            }

            // Tarjeta HUD interactiva en el lienzo real
            int cx = getCardX();
            int cy = getCardY();
            NowPlayingHudOverlay.renderHudCard(graphics, cx, cy, hudConfig, getPreviewTitle(), System.currentTimeMillis(), true);

            // Etiqueta discreta debajo de la tarjeta
            String dragHint = draggingCard ? "Soltando para aplicar a todos..." : "Arrastrame para mover";
            graphics.drawString(this.font, dragHint, cx, cy + NowPlayingHudOverlay.getScaledHeight(hudConfig) + 4, 0xCCFFFFFF, true);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
