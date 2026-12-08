package com.minemusica.api;

import com.minemusica.audio.ServerAudioManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * API publica de MineMusica para integracion con futuros mods (ej. Mod de Zonas).
 * Permite reproducir, detener y gestionar pistas por jugador o globalmente.
 */
public final class MineMusicaAPI {

    private static final Map<UUID, String> PLAYER_ACTIVE_ZONES = new ConcurrentHashMap<>();

    private MineMusicaAPI() {}

    public static void playTrackForPlayer(ServerPlayer player, String trackFile, boolean loop) {
        ServerAudioManager.playForPlayer(player, trackFile, loop);
    }

    public static void playTrackForAll(MinecraftServer server, String trackFile, boolean loop) {
        ServerAudioManager.playForAll(server, trackFile, loop);
    }

    public static void stopForPlayer(ServerPlayer player) {
        PLAYER_ACTIVE_ZONES.remove(player.getUUID());
        ServerAudioManager.stopForPlayer(player);
    }

    public static void stopForAll(MinecraftServer server) {
        PLAYER_ACTIVE_ZONES.clear();
        ServerAudioManager.stopForAll(server);
    }

    public static void onPlayerEnterZone(ServerPlayer player, String zoneId, String trackFile, boolean loop) {
        String currentZone = PLAYER_ACTIVE_ZONES.get(player.getUUID());
        if (zoneId != null && zoneId.equals(currentZone)) {
            return;
        }
        PLAYER_ACTIVE_ZONES.put(player.getUUID(), zoneId);
        playTrackForPlayer(player, trackFile, loop);
    }

    public static void onPlayerLeaveZone(ServerPlayer player, String zoneId) {
        String currentZone = PLAYER_ACTIVE_ZONES.get(player.getUUID());
        if (zoneId != null && zoneId.equals(currentZone)) {
            stopForPlayer(player);
        }
    }

    public static List<String> getAvailableTracks() {
        return ServerAudioManager.listTracks();
    }

    public static String formatTrackTitle(String fileName) {
        if (fileName == null) return "";
        int lastDot = fileName.lastIndexOf('.');
        String clean = (lastDot > 0) ? fileName.substring(0, lastDot) : fileName;
        return clean.replace('_', ' ').trim();
    }
}
