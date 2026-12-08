package com.minemusica.audio;

import com.minemusica.MineMusicaMod;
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

    private static float globalVolume = 0.8f;
    private static boolean showDiscHud = true;
    private static boolean showSubtitles = true;
    private static String currentGlobalTrack = "";

    private static final Map<String, Map<Integer, byte[]>> UPLOAD_BUFFERS = new ConcurrentHashMap<>();

    public static void init(MinecraftServer server) {
        tracksDir = server.getServerDirectory().resolve("config").resolve("minemusica").resolve("tracks");
        try {
            Files.createDirectories(tracksDir);
        } catch (IOException e) {
            MineMusicaMod.LOGGER.error("No se pudo crear la carpeta de pistas de MineMusica", e);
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
        UPLOAD_BUFFERS.computeIfAbsent(safeName, k -> new ConcurrentHashMap<>()).put(chunkIndex, data);

        Map<Integer, byte[]> chunks = UPLOAD_BUFFERS.get(safeName);
        if (chunks.size() == totalChunks) {
            try {
                Path target = tracksDir.resolve(safeName);
                int totalSize = chunks.values().stream().mapToInt(b -> b.length).sum();
                byte[] full = new byte[totalSize];
                int pos = 0;
                for (int i = 0; i < totalChunks; i++) {
                    byte[] part = chunks.get(i);
                    System.arraycopy(part, 0, full, pos, part.length);
                    pos += part.length;
                }
                Files.write(target, full);
                UPLOAD_BUFFERS.remove(safeName);
                MineMusicaMod.LOGGER.info("Pista importada por admin {}: {}", sender.getName().getString(), safeName);
                MineMusicaNetwork.sendSyncState(sender);
            } catch (IOException e) {
                MineMusicaMod.LOGGER.error("Error guardando pista subida: " + safeName, e);
            }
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
            MineMusicaNetwork.sendPlayTrack(player, trackFile, globalVolume, showDiscHud, showSubtitles, loop);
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

    public static void updateSettings(MinecraftServer server, float volume, boolean discHud, boolean subtitles) {
        globalVolume = Math.max(0.0f, Math.min(1.0f, volume));
        showDiscHud = discHud;
        showSubtitles = subtitles;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            MineMusicaNetwork.sendSettingsUpdate(player, globalVolume, showDiscHud, showSubtitles);
        }
    }

    public static float getGlobalVolume() { return globalVolume; }
    public static boolean isShowDiscHud() { return showDiscHud; }
    public static boolean isShowSubtitles() { return showSubtitles; }
    public static String getCurrentGlobalTrack() { return currentGlobalTrack; }
}
