package com.minemusica.network;

import com.minemusica.MineMusicaMod;
import com.minemusica.audio.ClientAudioPlayer;
import com.minemusica.audio.ServerAudioManager;
import com.minemusica.client.gui.AdminMusicScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

import java.util.ArrayList;
import java.util.List;

public class MineMusicaNetwork {

    private static final int PROTOCOL_VERSION = 1;
    public static final SimpleChannel CHANNEL = ChannelBuilder
            .named(ResourceLocation.fromNamespaceAndPath(MineMusicaMod.MOD_ID, "main"))
            .networkProtocolVersion(PROTOCOL_VERSION)
            .simpleChannel();

    private static int id = 0;

    public static void register() {
        CHANNEL.messageBuilder(C2SUploadChunk.class, id++)
                .encoder(C2SUploadChunk::encode)
                .decoder(C2SUploadChunk::decode)
                .consumerMainThread(C2SUploadChunk::handle)
                .add();

        CHANNEL.messageBuilder(C2SAdminAction.class, id++)
                .encoder(C2SAdminAction::encode)
                .decoder(C2SAdminAction::decode)
                .consumerMainThread(C2SAdminAction::handle)
                .add();

        CHANNEL.messageBuilder(S2COpenGui.class, id++)
                .encoder(S2COpenGui::encode)
                .decoder(S2COpenGui::decode)
                .consumerMainThread(S2COpenGui::handle)
                .add();

        CHANNEL.messageBuilder(S2CAudioChunk.class, id++)
                .encoder(S2CAudioChunk::encode)
                .decoder(S2CAudioChunk::decode)
                .consumerMainThread(S2CAudioChunk::handle)
                .add();

        CHANNEL.messageBuilder(S2CPlayTrack.class, id++)
                .encoder(S2CPlayTrack::encode)
                .decoder(S2CPlayTrack::decode)
                .consumerMainThread(S2CPlayTrack::handle)
                .add();

        CHANNEL.messageBuilder(S2CStopTrack.class, id++)
                .encoder((msg, buf) -> {})
                .decoder(buf -> new S2CStopTrack())
                .consumerMainThread(S2CStopTrack::handle)
                .add();

        CHANNEL.messageBuilder(S2CSettingsUpdate.class, id++)
                .encoder(S2CSettingsUpdate::encode)
                .decoder(S2CSettingsUpdate::decode)
                .consumerMainThread(S2CSettingsUpdate::handle)
                .add();
    }

    public static void sendOpenGui(ServerPlayer player) {
        CHANNEL.send(new S2COpenGui(
                ServerAudioManager.listTracks(),
                ServerAudioManager.getGlobalVolume(),
                ServerAudioManager.isShowDiscHud(),
                ServerAudioManager.isShowSubtitles(),
                ServerAudioManager.getCurrentGlobalTrack()
        ), PacketDistributor.PLAYER.with(player));
    }

    public static void sendSyncState(ServerPlayer player) {
        sendOpenGui(player);
    }

    public static void sendAudioChunk(ServerPlayer player, String file, int idx, int total, byte[] data) {
        CHANNEL.send(new S2CAudioChunk(file, idx, total, data), PacketDistributor.PLAYER.with(player));
    }

    public static void sendPlayTrack(ServerPlayer player, String file, float vol, boolean disc, boolean subs, boolean loop) {
        CHANNEL.send(new S2CPlayTrack(file, vol, disc, subs, loop), PacketDistributor.PLAYER.with(player));
    }

    public static void sendStopTrack(ServerPlayer player) {
        CHANNEL.send(new S2CStopTrack(), PacketDistributor.PLAYER.with(player));
    }

    public static void sendSettingsUpdate(ServerPlayer player, float vol, boolean disc, boolean subs) {
        CHANNEL.send(new S2CSettingsUpdate(vol, disc, subs), PacketDistributor.PLAYER.with(player));
    }

    public record C2SUploadChunk(String fileName, int index, int total, byte[] data) {
        public static void encode(C2SUploadChunk msg, FriendlyByteBuf buf) {
            buf.writeUtf(msg.fileName);
            buf.writeInt(msg.index);
            buf.writeInt(msg.total);
            buf.writeByteArray(msg.data);
        }
        public static C2SUploadChunk decode(FriendlyByteBuf buf) {
            return new C2SUploadChunk(buf.readUtf(), buf.readInt(), buf.readInt(), buf.readByteArray());
        }
        public static void handle(C2SUploadChunk msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer sender = ctx.getSender();
            if (sender != null && sender.hasPermissions(2)) {
                ServerAudioManager.receiveUploadChunk(msg.fileName, msg.index, msg.total, msg.data, sender);
            }
        }
    }

    public record C2SAdminAction(int action, String track, float volume, boolean discHud, boolean subtitles, boolean loop) {
        public static final int ACTION_OPEN_REQUEST = 0;
        public static final int ACTION_PLAY = 1;
        public static final int ACTION_STOP = 2;
        public static final int ACTION_UPDATE_SETTINGS = 3;

        public static void encode(C2SAdminAction msg, FriendlyByteBuf buf) {
            buf.writeInt(msg.action);
            buf.writeUtf(msg.track);
            buf.writeFloat(msg.volume);
            buf.writeBoolean(msg.discHud);
            buf.writeBoolean(msg.subtitles);
            buf.writeBoolean(msg.loop);
        }
        public static C2SAdminAction decode(FriendlyByteBuf buf) {
            return new C2SAdminAction(buf.readInt(), buf.readUtf(), buf.readFloat(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
        }
        public static void handle(C2SAdminAction msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer sender = ctx.getSender();
            if (sender == null || !sender.hasPermissions(2)) return;

            switch (msg.action) {
                case ACTION_OPEN_REQUEST -> sendOpenGui(sender);
                case ACTION_PLAY -> ServerAudioManager.playForAll(sender.getServer(), msg.track, msg.loop);
                case ACTION_STOP -> ServerAudioManager.stopForAll(sender.getServer());
                case ACTION_UPDATE_SETTINGS -> ServerAudioManager.updateSettings(sender.getServer(), msg.volume, msg.discHud, msg.subtitles);
            }
        }
    }

    public record S2COpenGui(List<String> tracks, float volume, boolean discHud, boolean subtitles, String currentTrack) {
        public static void encode(S2COpenGui msg, FriendlyByteBuf buf) {
            buf.writeInt(msg.tracks.size());
            for (String t : msg.tracks) buf.writeUtf(t);
            buf.writeFloat(msg.volume);
            buf.writeBoolean(msg.discHud);
            buf.writeBoolean(msg.subtitles);
            buf.writeUtf(msg.currentTrack);
        }
        public static S2COpenGui decode(FriendlyByteBuf buf) {
            int size = buf.readInt();
            List<String> list = new ArrayList<>(size);
            for (int i = 0; i < size; i++) list.add(buf.readUtf());
            return new S2COpenGui(list, buf.readFloat(), buf.readBoolean(), buf.readBoolean(), buf.readUtf());
        }
        public static void handle(S2COpenGui msg, CustomPayloadEvent.Context ctx) {
            Minecraft.getInstance().setScreen(new AdminMusicScreen(msg.tracks, msg.volume, msg.discHud, msg.subtitles, msg.currentTrack));
        }
    }

    public record S2CAudioChunk(String fileName, int index, int total, byte[] data) {
        public static void encode(S2CAudioChunk msg, FriendlyByteBuf buf) {
            buf.writeUtf(msg.fileName);
            buf.writeInt(msg.index);
            buf.writeInt(msg.total);
            buf.writeByteArray(msg.data);
        }
        public static S2CAudioChunk decode(FriendlyByteBuf buf) {
            return new S2CAudioChunk(buf.readUtf(), buf.readInt(), buf.readInt(), buf.readByteArray());
        }
        public static void handle(S2CAudioChunk msg, CustomPayloadEvent.Context ctx) {
            ClientAudioPlayer.receiveChunk(msg.fileName, msg.index, msg.total, msg.data);
        }
    }

    public record S2CPlayTrack(String fileName, float volume, boolean discHud, boolean subtitles, boolean loop) {
        public static void encode(S2CPlayTrack msg, FriendlyByteBuf buf) {
            buf.writeUtf(msg.fileName);
            buf.writeFloat(msg.volume);
            buf.writeBoolean(msg.discHud);
            buf.writeBoolean(msg.subtitles);
            buf.writeBoolean(msg.loop);
        }
        public static S2CPlayTrack decode(FriendlyByteBuf buf) {
            return new S2CPlayTrack(buf.readUtf(), buf.readFloat(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
        }
        public static void handle(S2CPlayTrack msg, CustomPayloadEvent.Context ctx) {
            ClientAudioPlayer.play(msg.fileName, msg.volume, msg.discHud, msg.subtitles, msg.loop);
        }
    }

    public record S2CStopTrack() {
        public static void handle(S2CStopTrack msg, CustomPayloadEvent.Context ctx) {
            ClientAudioPlayer.stop();
        }
    }

    public record S2CSettingsUpdate(float volume, boolean discHud, boolean subtitles) {
        public static void encode(S2CSettingsUpdate msg, FriendlyByteBuf buf) {
            buf.writeFloat(msg.volume);
            buf.writeBoolean(msg.discHud);
            buf.writeBoolean(msg.subtitles);
        }
        public static S2CSettingsUpdate decode(FriendlyByteBuf buf) {
            return new S2CSettingsUpdate(buf.readFloat(), buf.readBoolean(), buf.readBoolean());
        }
        public static void handle(S2CSettingsUpdate msg, CustomPayloadEvent.Context ctx) {
            ClientAudioPlayer.updateSettings(msg.volume, msg.discHud, msg.subtitles);
        }
    }
}
