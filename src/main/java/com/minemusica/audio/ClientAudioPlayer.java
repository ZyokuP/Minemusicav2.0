package com.minemusica.audio;

import com.minemusica.MineMusicaMod;
import com.minemusica.api.MineMusicaAPI;
import com.minemusica.client.gui.NowPlayingHudOverlay;
import com.minemusica.config.HudConfig;
import javazoom.jl.decoder.JavaLayerException;
import javazoom.jl.player.JavaSoundAudioDevice;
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

    private static volatile float currentVolume = 0.8f;

    /**
     * Dispositivo de audio personalizado para JLayer que aplica el volumen en tiempo real
     * directamente sobre las muestras PCM del MP3.
     */
    private static class VolumeAudioDevice extends JavaSoundAudioDevice {
        @Override
        protected void writeImpl(short[] samples, int offs, int len) throws JavaLayerException {
            float vol = currentVolume;
            if (vol <= 0.001f) {
                short[] silence = new short[len];
                super.writeImpl(silence, 0, len);
                return;
            }
            if (vol < 0.999f) {
                float gain = vol * vol;
                short[] scaled = new short[len];
                for (int i = 0; i < len; i++) {
                    int val = Math.round(samples[offs + i] * gain);
                    scaled[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, val));
                }
                super.writeImpl(scaled, 0, len);
            } else {
                super.writeImpl(samples, offs, len);
            }
        }
    }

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

    public static void play(String fileName, float volume, boolean loop, HudConfig hudConfig) {
        stop();
        currentVolume = Math.max(0.0f, Math.min(1.0f, volume));
        String cleanTitle = MineMusicaAPI.formatTrackTitle(fileName);
        NowPlayingHudOverlay.updateConfig(hudConfig);
        NowPlayingHudOverlay.triggerNowPlaying(cleanTitle);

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
            activeMp3Player = new AdvancedPlayer(bais, new VolumeAudioDevice());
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
        if (clip == null) return;
        if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            float dB = (volume <= 0.001f) ? gain.getMinimum() : (float) (20.0 * Math.log10(volume));
            gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), dB)));
        } else if (clip.isControlSupported(FloatControl.Type.VOLUME)) {
            FloatControl volCtrl = (FloatControl) clip.getControl(FloatControl.Type.VOLUME);
            volCtrl.setValue(Math.max(volCtrl.getMinimum(), Math.min(volCtrl.getMaximum(), volume)));
        }
    }

    public static void updateVolume(float volume) {
        currentVolume = Math.max(0.0f, Math.min(1.0f, volume));
        applyClipVolume(activeClip, currentVolume);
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
}
