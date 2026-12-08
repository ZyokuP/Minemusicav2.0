package com.minemusica.audio;

import com.minemusica.MineMusicaMod;
import com.minemusica.config.HudConfig;
import com.minemusica.network.MineMusicaNetwork;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

public class ServerAudioManager {

    private static final int CHUNK_SIZE = 24 * 1024;
    private static Path tracksDir;
    private static Path imagesDir;

    private static float globalVolume = 0.8f;
    private static String currentGlobalTrack = "";
    private static HudConfig hudConfig = new HudConfig();

    private static final Map<String, Map<Integer, byte[]>> UPLOAD_AUDIO_BUFFERS = new ConcurrentHashMap<>();
    private static final Map<String, Map<Integer, byte[]>> UPLOAD_IMAGE_BUFFERS = new ConcurrentHashMap<>();

    public static void init(MinecraftServer server) {
        Path base = server.getServerDirectory().resolve("config").resolve("minemusica");
        tracksDir = base.resolve("tracks");
        imagesDir = base.resolve("images");
        try {
            Files.createDirectories(tracksDir);
            Files.createDirectories(imagesDir);
        } catch (IOException e) {
            MineMusicaMod.LOGGER.error("No se pudieron crear las carpetas de MineMusica", e);
        }
    }

    public static List<String> listTracks() {
        if (tracksDir == null || !Files.exists(tracksDir)) return Collections.emptyList();
        List<String> result = new ArrayList<>();
        try (Stream<Path> stream = Files.list(tracksDir)) {
            stream.filter(Files::isRegularFile)
                  .map(p -> p.getFileName().toString())
                  .filter(ServerAudioManager::isSupportedAudio)
                  .sorted(String.CASE_INSENSITIVE_ORDER)
                  .forEach(result::add);
        } catch (IOException e) {
            MineMusicaMod.LOGGER.error("Error listando pistas", e);
        }
        return result;
    }

    public static boolean isSupportedAudio(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".mp3") || lower.endsWith(".wav") || lower.endsWith(".aiff")
                || lower.endsWith(".au") || lower.endsWith(".ogg");
    }

    public static void receiveUploadChunk(String fileName, int chunkIndex, int totalChunks, byte[] data, ServerPlayer sender) {
        String safeName = Path.of(fileName).getFileName().toString();
        UPLOAD_AUDIO_BUFFERS.computeIfAbsent(safeName, k -> new ConcurrentHashMap<>()).put(chunkIndex, data);

        Map<Integer, byte[]> chunks = UPLOAD_AUDIO_BUFFERS.get(safeName);
        if (chunks.size() == totalChunks) {
            try {
                Path target = tracksDir.resolve(safeName);
                Files.write(target, assembleChunks(chunks, totalChunks));
                UPLOAD_AUDIO_BUFFERS.remove(safeName);
                MineMusicaMod.LOGGER.info("Pista importada por admin {}: {}", sender.getName().getString(), safeName);
                MineMusicaNetwork.sendOpenGui(sender);
            } catch (IOException e) {
                MineMusicaMod.LOGGER.error("Error guardando pista subida: " + safeName, e);
            }
        }
    }

    public static void receiveImageChunk(String fileName, int chunkIndex, int totalChunks, byte[] data, ServerPlayer sender) {
        String safeName = Path.of(fileName).getFileName().toString();
        UPLOAD_IMAGE_BUFFERS.computeIfAbsent(safeName, k -> new ConcurrentHashMap<>()).put(chunkIndex, data);

        Map<Integer, byte[]> chunks = UPLOAD_IMAGE_BUFFERS.get(safeName);
        if (chunks.size() == totalChunks) {
            try {
                byte[] full = assembleChunks(chunks, totalChunks);
                Path target = imagesDir.resolve(safeName);
                Files.write(target, full);
                UPLOAD_IMAGE_BUFFERS.remove(safeName);

                hudConfig.customImageName = safeName;
                hudConfig.useCustomImage = true;

                MineMusicaMod.LOGGER.info("Imagen HUD importada por admin {}: {}", sender.getName().getString(), safeName);
                broadcastImageAndHud(sender.getServer(), safeName, full);
                MineMusicaNetwork.sendOpenGui(sender);
            } catch (IOException e) {
                MineMusicaMod.LOGGER.error("Error guardando imagen subida: " + safeName, e);
            }
        }
    }

    private static byte[] assembleChunks(Map<Integer, byte[]> chunks, int totalChunks) {
        int totalSize = chunks.values().stream().mapToInt(b -> b.length).sum();
        byte[] full = new byte[totalSize];
        int pos = 0;
        for (int i = 0; i < totalChunks; i++) {
            byte[] part = chunks.get(i);
            System.arraycopy(part, 0, full, pos, part.length);
            pos += part.length;
        }
        return full;
    }

    public static void broadcastImageAndHud(MinecraftServer server, String imageName, byte[] imageBytes) {
        if (server == null) return;
        int totalChunks = (int) Math.ceil((double) imageBytes.length / CHUNK_SIZE);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            for (int i = 0; i < totalChunks; i++) {
                int start = i * CHUNK_SIZE;
                int len = Math.min(CHUNK_SIZE, imageBytes.length - start);
                byte[] chunk = Arrays.copyOfRange(imageBytes, start, start + len);
                MineMusicaNetwork.sendImageChunk(player, imageName, i, totalChunks, chunk);
            }
            MineMusicaNetwork.sendHudConfigUpdate(player, hudConfig);
        }
    }

    public static void syncHudToPlayer(ServerPlayer player) {
        if (hudConfig.useCustomImage && hudConfig.customImageName != null && !hudConfig.customImageName.isEmpty() && imagesDir != null) {
            Path img = imagesDir.resolve(hudConfig.customImageName);
            if (Files.exists(img)) {
                try {
                    byte[] bytes = Files.readAllBytes(img);
                    int totalChunks = (int) Math.ceil((double) bytes.length / CHUNK_SIZE);
                    for (int i = 0; i < totalChunks; i++) {
                        int start = i * CHUNK_SIZE;
                        int len = Math.min(CHUNK_SIZE, bytes.length - start);
                        byte[] chunk = Arrays.copyOfRange(bytes, start, start + len);
                        MineMusicaNetwork.sendImageChunk(player, hudConfig.customImageName, i, totalChunks, chunk);
                    }
                } catch (IOException ignored) {}
            }
        }
        MineMusicaNetwork.sendHudConfigUpdate(player, hudConfig);
    }

    public static void updateHudConfig(MinecraftServer server, HudConfig newConfig) {
        hudConfig = newConfig.copy();
        if (server == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            MineMusicaNetwork.sendHudConfigUpdate(player, hudConfig);
        }
    }

    public static void playForAll(MinecraftServer server, String trackFile, boolean loop) {
        currentGlobalTrack = trackFile;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            playForPlayer(player, trackFile, loop);
        }
    }

    public static void playForPlayer(ServerPlayer player, String trackFile, boolean loop) {
        if (tracksDir == null) return;
        Path file = tracksDir.resolve(trackFile);
        if (!Files.exists(file)) return;

        try {
            byte[] allBytes = Files.readAllBytes(file);
            int totalChunks = (int) Math.ceil((double) allBytes.length / CHUNK_SIZE);
            for (int i = 0; i < totalChunks; i++) {
                int start = i * CHUNK_SIZE;
                int len = Math.min(CHUNK_SIZE, allBytes.length - start);
                byte[] chunk = Arrays.copyOfRange(allBytes, start, start + len);
                MineMusicaNetwork.sendAudioChunk(player, trackFile, i, totalChunks, chunk);
            }
            MineMusicaNetwork.sendPlayTrack(player, trackFile, globalVolume, loop, hudConfig);
        } catch (IOException e) {
            MineMusicaMod.LOGGER.error("Error enviando audio a jugador " + player.getName().getString(), e);
        }
    }

    public static void stopForAll(MinecraftServer server) {
        currentGlobalTrack = "";
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            MineMusicaNetwork.sendStopTrack(player);
        }
    }

    public static void stopForPlayer(ServerPlayer player) {
        MineMusicaNetwork.sendStopTrack(player);
    }

    public static void updateVolume(MinecraftServer server, float volume) {
        globalVolume = Math.max(0.0f, Math.min(1.0f, volume));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            MineMusicaNetwork.sendVolumeUpdate(player, globalVolume);
        }
    }

    public static float getGlobalVolume() { return globalVolume; }
    public static String getCurrentGlobalTrack() { return currentGlobalTrack; }
    public static HudConfig getHudConfig() { return hudConfig; }
}
