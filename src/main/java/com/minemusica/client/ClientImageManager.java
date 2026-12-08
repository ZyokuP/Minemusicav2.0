package com.minemusica.client;

import com.minemusica.MineMusicaMod;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ClientImageManager {

    private static final Map<String, Map<Integer, byte[]>> INCOMING_IMAGES = new ConcurrentHashMap<>();
    private static final Map<String, ResourceLocation> LOADED_TEXTURES = new ConcurrentHashMap<>();

    private static Path getImageCacheDir() {
        Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("minemusica_cache").resolve("images");
        try {
            Files.createDirectories(dir);
        } catch (IOException ignored) {}
        return dir;
    }

    public static void receiveChunk(String fileName, int index, int total, byte[] data) {
        INCOMING_IMAGES.computeIfAbsent(fileName, k -> new ConcurrentHashMap<>()).put(index, data);
        Map<Integer, byte[]> map = INCOMING_IMAGES.get(fileName);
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
                Files.write(getImageCacheDir().resolve(fileName), full);
                INCOMING_IMAGES.remove(fileName);
                registerTexture(fileName, full);
            } catch (IOException e) {
                MineMusicaMod.LOGGER.error("Error guardando imagen en cache", e);
            }
        }
    }

    public static void registerTexture(String fileName, byte[] bytes) {
        Minecraft.getInstance().execute(() -> {
            try (ByteArrayInputStream bais = new ByteArrayInputStream(bytes)) {
                NativeImage image = NativeImage.read(bais);
                DynamicTexture texture = new DynamicTexture(image);
                String safeKey = "custom_img_" + Math.abs(fileName.hashCode());
                ResourceLocation loc = ResourceLocation.fromNamespaceAndPath(MineMusicaMod.MOD_ID, safeKey);
                Minecraft.getInstance().getTextureManager().register(loc, texture);
                LOADED_TEXTURES.put(fileName, loc);
            } catch (Exception e) {
                MineMusicaMod.LOGGER.error("Error cargando textura PNG: " + fileName, e);
            }
        });
    }

    public static ResourceLocation getTexture(String fileName) {
        if (fileName == null || fileName.isEmpty()) return null;
        ResourceLocation loc = LOADED_TEXTURES.get(fileName);
        if (loc != null) return loc;

        Path cached = getImageCacheDir().resolve(fileName);
        if (Files.exists(cached)) {
            try {
                registerTexture(fileName, Files.readAllBytes(cached));
            } catch (IOException ignored) {}
        }
        return LOADED_TEXTURES.get(fileName);
    }
}
