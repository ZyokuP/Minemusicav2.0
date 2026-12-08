package com.minemusica.network;

import com.minemusica.MineMusicaMod;
import com.minemusica.audio.ClientAudioPlayer;
import com.minemusica.audio.ServerAudioManager;
import com.minemusica.client.ClientImageManager;
import com.minemusica.client.gui.AdminMusicScreen;
import com.minemusica.client.gui.NowPlayingHudOverlay;
import com.minemusica.config.HudConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

import java.util.ArrayList;
import java.util.List;

public class MineMusicaNetwork {

    private static final int PROTOCOL_VERSION = 4;
    public static final SimpleChannel CHANNEL = ChannelBuilder
            .named(ResourceLocation.fromNamespaceAndPath(MineMusicaMod.MOD_ID, "main"))
            .networkProtocolVersion(PROTOCOL_VERSION)
            .simpleChannel();

    private static int id = 0;

    public static void register() {
        CHANNEL.messageBuilder(C2SUploadAudioChunk.class, id++)
                .encoder(C2SUploadAudioChunk::encode).decoder(C2SUploadAudioChunk::decode)
                .consumerMainThread(C2SUploadAudioChunk::handle).add();

        CHANNEL.messageBuilder(C2SUploadImageChunk.class, id++)
                .encoder(C2SUploadImageChunk::encode).decoder(C2SUploadImageChunk::decode)
                .consumerMainThread(C2SUploadImageChunk::handle).add();

        CHANNEL.messageBuilder(C2SAdminAction.class, id++)
                .encoder(C2SAdminAction::encode).decoder(C2SAdminAction::decode)
                .consumerMainThread(C2SAdminAction::handle).add();

        CHANNEL.messageBuilder(C2SUpdateHudConfig.class, id++)
                .encoder(C2SUpdateHudConfig::encode).decoder(C2SUpdateHudConfig::decode)
                .consumerMainThread(C2SUpdateHudConfig::handle).add();

        CHANNEL.messageBuilder(S2COpenGui.class, id++)
                .encoder(S2COpenGui::encode).decoder(S2COpenGui::decode)
                .consumerMainThread(S2COpenGui::handle).add();

        CHANNEL.messageBuilder(S2CAudioChunk.class, id++)
                .encoder(S2CAudioChunk::encode).decoder(S2CAudioChunk::decode)
                .consumerMainThread(S2CAudioChunk::handle).add();

        CHANNEL.messageBuilder(S2CImageChunk.class, id++)
                .encoder(S2CImageChunk::encode).decoder(S2CImageChunk::decode)
                .consumerMainThread(S2CImageChunk::handle).add();

        CHANNEL.messageBuilder(S2CPlayTrack.class, id++)
                .encoder(S2CPlayTrack::encode).decoder(S2CPlayTrack::decode)
                .consumerMainThread(S2CPlayTrack::handle).add();

        CHANNEL.messageBuilder(S2CStopTrack.class, id++)
                .encoder((msg, buf) -> {}).decoder(buf -> new S2CStopTrack())
                .consumerMainThread(S2CStopTrack::handle).add();

        CHANNEL.messageBuilder(S2CVolumeUpdate.class, id++)
                .encoder(S2CVolumeUpdate::encode).decoder(S2CVolumeUpdate::decode)
                .consumerMainThread(S2CVolumeUpdate::handle).add();

        CHANNEL.messageBuilder(S2CHudConfigUpdate.class, id++)
                .encoder(S2CHudConfigUpdate::encode).decoder(S2CHudConfigUpdate::decode)
                .consumerMainThread(S2CHudConfigUpdate::handle).add();
    }

    public static void sendOpenGui(ServerPlayer player) {
        List<String> onlinePlayers = new ArrayList<>();
        MinecraftServer server = player.getServer();
        if (server != null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                onlinePlayers.add(p.getGameProfile().getName());
            }
        }
        CHANNEL.send(new S2COpenGui(
                ServerAudioManager.listTracks(),
                onlinePlayers,
                ServerAudioManager.getGlobalVolume(),
                ServerAudioManager.getCurrentGlobalTrack(),
                ServerAudioManager.getHudConfig()
        ), PacketDistributor.PLAYER.with(player));
    }

    public static void sendAudioChunk(ServerPlayer player, String file, int idx, int total, byte[] data) {
        CHANNEL.send(new S2CAudioChunk(file, idx, total, data), PacketDistributor.PLAYER.with(player));
    }

    public static void sendImageChunk(ServerPlayer player, String file, int idx, int total, byte[] data) {
        CHANNEL.send(new S2CImageChunk(file, idx, total, data), PacketDistributor.PLAYER.with(player));
    }

    public static void sendPlayTrack(ServerPlayer player, String file, float vol, boolean loop, HudConfig cfg) {
        CHANNEL.send(new S2CPlayTrack(file, vol, loop, cfg), PacketDistributor.PLAYER.with(player));
    }

    public static void sendStopTrack(ServerPlayer player) {
        CHANNEL.send(new S2CStopTrack(), PacketDistributor.PLAYER.with(player));
    }

    public static void sendVolumeUpdate(ServerPlayer player, float vol) {
        CHANNEL.send(new S2CVolumeUpdate(vol), PacketDistributor.PLAYER.with(player));
    }

    public static void sendHudConfigUpdate(ServerPlayer player, HudConfig cfg) {
        CHANNEL.send(new S2CHudConfigUpdate(cfg), PacketDistributor.PLAYER.with(player));
    }

    // --- PACKETS ---

    public record C2SUploadAudioChunk(String fileName, int index, int total, byte[] data) {
        public static void encode(C2SUploadAudioChunk msg, FriendlyByteBuf buf) {
            buf.writeUtf(msg.fileName); buf.writeInt(msg.index); buf.writeInt(msg.total); buf.writeByteArray(msg.data);
        }
        public static C2SUploadAudioChunk decode(FriendlyByteBuf buf) {
            return new C2SUploadAudioChunk(buf.readUtf(), buf.readInt(), buf.readInt(), buf.readByteArray());
        }
        public static void handle(C2SUploadAudioChunk msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer sender = ctx.getSender();
            if (sender != null && sender.hasPermissions(2)) {
                ServerAudioManager.receiveUploadChunk(msg.fileName, msg.index, msg.total, msg.data, sender);
            }
        }
    }

    public record C2SUploadImageChunk(String fileName, int index, int total, byte[] data) {
        public static void encode(C2SUploadImageChunk msg, FriendlyByteBuf buf) {
            buf.writeUtf(msg.fileName); buf.writeInt(msg.index); buf.writeInt(msg.total); buf.writeByteArray(msg.data);
        }
        public static C2SUploadImageChunk decode(FriendlyByteBuf buf) {
            return new C2SUploadImageChunk(buf.readUtf(), buf.readInt(), buf.readInt(), buf.readByteArray());
        }
        public static void handle(C2SUploadImageChunk msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer sender = ctx.getSender();
            if (sender != null && sender.hasPermissions(2)) {
                ServerAudioManager.receiveImageChunk(msg.fileName, msg.index, msg.total, msg.data, sender);
            }
        }
    }

    public record C2SAdminAction(int action, String track, String targetPlayer, float volume, boolean loop) {
        public static final int ACTION_OPEN_REQUEST = 0;
        public static final int ACTION_PLAY = 1;
        public static final int ACTION_STOP = 2;
        public static final int ACTION_VOLUME = 3;

        public static void encode(C2SAdminAction msg, FriendlyByteBuf buf) {
            buf.writeInt(msg.action);
            buf.writeUtf(msg.track == null ? "" : msg.track);
            buf.writeUtf(msg.targetPlayer == null ? "" : msg.targetPlayer);
            buf.writeFloat(msg.volume);
            buf.writeBoolean(msg.loop);
        }
        public static C2SAdminAction decode(FriendlyByteBuf buf) {
            return new C2SAdminAction(buf.readInt(), buf.readUtf(), buf.readUtf(), buf.readFloat(), buf.readBoolean());
        }
        public static void handle(C2SAdminAction msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer sender = ctx.getSender();
            if (sender == null || !sender.hasPermissions(2)) return;
            MinecraftServer server = sender.getServer();
            if (server == null) return;

            boolean isAll = msg.targetPlayer == null || msg.targetPlayer.isEmpty() || msg.targetPlayer.equals("ALL");

            switch (msg.action) {
                case ACTION_OPEN_REQUEST -> sendOpenGui(sender);
                case ACTION_PLAY -> {
                    if (isAll) {
                        ServerAudioManager.playForAll(server, msg.track, msg.loop);
                    } else {
                        ServerPlayer target = server.getPlayerList().getPlayerByName(msg.targetPlayer);
                        if (target != null) {
                            ServerAudioManager.playForPlayer(target, msg.track, msg.loop);
                        }
                    }
                }
                case ACTION_STOP -> {
                    if (isAll) {
                        ServerAudioManager.stopForAll(server);
                    } else {
                        ServerPlayer target = server.getPlayerList().getPlayerByName(msg.targetPlayer);
                        if (target != null) {
                            ServerAudioManager.stopForPlayer(target);
                        }
                    }
                }
                case ACTION_VOLUME -> ServerAudioManager.updateVolume(server, msg.volume);
            }
        }
    }

    public record C2SUpdateHudConfig(HudConfig config) {
        public static void encode(C2SUpdateHudConfig msg, FriendlyByteBuf buf) { msg.config.encode(buf); }
        public static C2SUpdateHudConfig decode(FriendlyByteBuf buf) { return new C2SUpdateHudConfig(HudConfig.decode(buf)); }
        public static void handle(C2SUpdateHudConfig msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer sender = ctx.getSender();
            if (sender != null && sender.hasPermissions(2)) {
                ServerAudioManager.updateHudConfig(sender.getServer(), msg.config);
            }
        }
    }

    public record S2COpenGui(List<String> tracks, List<String> onlinePlayers, float volume, String currentTrack, HudConfig config) {
        public static void encode(S2COpenGui msg, FriendlyByteBuf buf) {
            buf.writeInt(msg.tracks.size());
            for (String t : msg.tracks) buf.writeUtf(t);
            buf.writeInt(msg.onlinePlayers.size());
            for (String p : msg.onlinePlayers) buf.writeUtf(p);
            buf.writeFloat(msg.volume);
            buf.writeUtf(msg.currentTrack);
            msg.config.encode(buf);
        }
        public static S2COpenGui decode(FriendlyByteBuf buf) {
            int trackSize = buf.readInt();
            List<String> trackList = new ArrayList<>(trackSize);
            for (int i = 0; i < trackSize; i++) trackList.add(buf.readUtf());
            int playerSize = buf.readInt();
            List<String> playerList = new ArrayList<>(playerSize);
            for (int i = 0; i < playerSize; i++) playerList.add(buf.readUtf());
            return new S2COpenGui(trackList, playerList, buf.readFloat(), buf.readUtf(), HudConfig.decode(buf));
        }
        public static void handle(S2COpenGui msg, CustomPayloadEvent.Context ctx) {
            Minecraft.getInstance().setScreen(new AdminMusicScreen(msg.tracks, msg.onlinePlayers, msg.volume, msg.currentTrack, msg.config));
        }
    }

    public record S2CAudioChunk(String fileName, int index, int total, byte[] data) {
        public static void encode(S2CAudioChunk msg, FriendlyByteBuf buf) {
            buf.writeUtf(msg.fileName); buf.writeInt(msg.index); buf.writeInt(msg.total); buf.writeByteArray(msg.data);
        }
        public static S2CAudioChunk decode(FriendlyByteBuf buf) {
            return new S2CAudioChunk(buf.readUtf(), buf.readInt(), buf.readInt(), buf.readByteArray());
        }
        public static void handle(S2CAudioChunk msg, CustomPayloadEvent.Context ctx) {
            ClientAudioPlayer.receiveChunk(msg.fileName, msg.index, msg.total, msg.data);
        }
    }

    public record S2CImageChunk(String fileName, int index, int total, byte[] data) {
        public static void encode(S2CImageChunk msg, FriendlyByteBuf buf) {
            buf.writeUtf(msg.fileName); buf.writeInt(msg.index); buf.writeInt(msg.total); buf.writeByteArray(msg.data);
        }
        public static S2CImageChunk decode(FriendlyByteBuf buf) {
            return new S2CImageChunk(buf.readUtf(), buf.readInt(), buf.readInt(), buf.readByteArray());
        }
        public static void handle(S2CImageChunk msg, CustomPayloadEvent.Context ctx) {
            ClientImageManager.receiveChunk(msg.fileName, msg.index, msg.total, msg.data);
        }
    }

    public record S2CPlayTrack(String fileName, float volume, boolean loop, HudConfig config) {
        public static void encode(S2CPlayTrack msg, FriendlyByteBuf buf) {
            buf.writeUtf(msg.fileName); buf.writeFloat(msg.volume); buf.writeBoolean(msg.loop); msg.config.encode(buf);
        }
        public static S2CPlayTrack decode(FriendlyByteBuf buf) {
            return new S2CPlayTrack(buf.readUtf(), buf.readFloat(), buf.readBoolean(), HudConfig.decode(buf));
        }
        public static void handle(S2CPlayTrack msg, CustomPayloadEvent.Context ctx) {
            ClientAudioPlayer.play(msg.fileName, msg.volume, msg.loop, msg.config);
        }
    }

    public record S2CStopTrack() {
        public static void handle(S2CStopTrack msg, CustomPayloadEvent.Context ctx) { ClientAudioPlayer.stop(); }
    }

    public record S2CVolumeUpdate(float volume) {
        public static void encode(S2CVolumeUpdate msg, FriendlyByteBuf buf) { buf.writeFloat(msg.volume); }
        public static S2CVolumeUpdate decode(FriendlyByteBuf buf) { return new S2CVolumeUpdate(buf.readFloat()); }
        public static void handle(S2CVolumeUpdate msg, CustomPayloadEvent.Context ctx) { ClientAudioPlayer.updateVolume(msg.volume); }
    }

    public record S2CHudConfigUpdate(HudConfig config) {
        public static void encode(S2CHudConfigUpdate msg, FriendlyByteBuf buf) { msg.config.encode(buf); }
        public static S2CHudConfigUpdate decode(FriendlyByteBuf buf) { return new S2CHudConfigUpdate(HudConfig.decode(buf)); }
        public static void handle(S2CHudConfigUpdate msg, CustomPayloadEvent.Context ctx) { NowPlayingHudOverlay.updateConfig(msg.config); }
    }
}
