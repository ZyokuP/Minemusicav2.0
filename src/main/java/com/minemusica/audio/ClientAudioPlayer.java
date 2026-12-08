package com.minemusica.audio;

import com.minemusica.MineMusicaMod;
import com.minemusica.api.MineMusicaAPI;
import com.minemusica.client.gui.NowPlayingHudOverlay;
import javazoom.jl.player.advanced.AdvancedPlayer;
import net.minecraft.client.Minecraft;

import javax.sound.sampled.*;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ClientAudioPlayer {

    private static final Map<String, Map<Integer, byte[]>> INCOMING_CHUNKS = new ConcurrentHashMap<>();
    private static Thread playbackThread;
    private static volatile boolean playing = false;
    private static Clip activeClip;
    private static AdvancedPlayer activeMp3Player;

    private static float currentVolume = 0.8f;
    private static boolean showDiscHud = true;
    private static boolean showSubtitles = true;
    private static String currentTitle = "";

    private static Path getCacheDir() {
        Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("minemusica_cache");
        try {
            Files.createDirectories(dir);
        } catch (IOException ignored) {}
        return dir;
    }

    public static void receiveChunk(String fileName, int index, int total, byte[] data) {
        INCOMING_CHUNKS.computeIfAbsent(fileName, k -> new ConcurrentHashMap<>()).put(index, data);
        Map<Integer, byte[]> map = INCOMING_CHUNKS.get(fileName);
        if (map.size() == total) {
            try {
                int totalSize = map.values().stream().mapToInt(b -> b.length).sum();
                byte[] full = new byte[totalSize];
                int pos = 0;
                for (int i = 0; i < total; i++) {
                    byte[] part = map.get(i);
                    System.arraycopy(part, 0, full, pos, part.length);
                    pos += part.length;
                }
                Files.write(getCacheDir().resolve(fileName), full);
                INCOMING_CHUNKS.remove(fileName);
            } catch (IOException e) {
                MineMusicaMod.LOGGER.error("Error guardando cache de audio", e);
            }
        }
    }

    public static void play(String fileName, float volume, boolean discHud, boolean subtitles, boolean loop) {
        stop();
        currentVolume = volume;
        showDiscHud = discHud;
        showSubtitles = subtitles;
        currentTitle = MineMusicaAPI.formatTrackTitle(fileName);

        NowPlayingHudOverlay.triggerNowPlaying(currentTitle, showDiscHud, showSubtitles);

        Path file = getCacheDir().resolve(fileName);
        if (!Files.exists(file)) return;

        playing = true;
        playbackThread = new Thread(() -> {
            do {
                try {
                    byte[] bytes = Files.readAllBytes(file);
                    if (fileName.toLowerCase().endsWith(".mp3")) {
                        playMp3(bytes);
                    } else {
                        playJavaSound(bytes);
                    }
                } catch (Exception e) {
                    MineMusicaMod.LOGGER.error("Error reproduciendo audio: " + fileName, e);
                    break;
                }
            } while (playing && loop);
        }, "MineMusica-Player");
        playbackThread.setDaemon(true);
        playbackThread.start();
    }

    private static void playMp3(byte[] bytes) throws Exception {
        try (ByteArrayInputStream bais = new ByteArrayInputStream(bytes)) {
            activeMp3Player = new AdvancedPlayer(bais);
            activeMp3Player.play();
        }
    }

    private static void playJavaSound(byte[] bytes) throws Exception {
        try (AudioInputStream ais = AudioSystem.getAudioInputStream(new ByteArrayInputStream(bytes))) {
            activeClip = AudioSystem.getClip();
            activeClip.open(ais);
            applyClipVolume(activeClip, currentVolume);
            activeClip.start();
            while (playing && activeClip.isRunning()) {
                Thread.sleep(50);
            }
            activeClip.close();
        }
    }

    private static void applyClipVolume(Clip clip, float volume) {
        if (clip != null && clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            float dB = (volume <= 0.001f) ? gain.getMinimum() : (float) (20.0 * Math.log10(volume));
            gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), dB)));
        }
    }

    public static void updateSettings(float volume, boolean discHud, boolean subtitles) {
        currentVolume = volume;
        showDiscHud = discHud;
        showSubtitles = subtitles;
        applyClipVolume(activeClip, currentVolume);
        NowPlayingHudOverlay.updateVisibility(showDiscHud, showSubtitles);
    }

    public static void stop() {
        playing = false;
        if (activeClip != null) {
            activeClip.stop();
            activeClip.close();
            activeClip = null;
        }
        if (activeMp3Player != null) {
            activeMp3Player.close();
            activeMp3Player = null;
        }
        if (playbackThread != null && playbackThread.isAlive()) {
            playbackThread.interrupt();
        }
        NowPlayingHudOverlay.clear();
    }

    public static float getCurrentVolume() { return currentVolume; }
    public static boolean isShowDiscHud() { return showDiscHud; }
    public static boolean isShowSubtitles() { return showSubtitles; }
}
