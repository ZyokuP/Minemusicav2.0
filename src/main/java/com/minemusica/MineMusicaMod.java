package com.minemusica;

import com.minemusica.audio.ServerAudioManager;
import com.minemusica.network.MineMusicaNetwork;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(MineMusicaMod.MOD_ID)
public class MineMusicaMod {
    public static final String MOD_ID = "minemusica";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public MineMusicaMod(FMLJavaModLoadingContext context) {
        IEventBus modEventBus = context.getModEventBus();
        modEventBus.addListener(this::commonSetup);
        MinecraftForge.EVENT_BUS.register(this);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(MineMusicaNetwork::register);
        LOGGER.info("MineMusic v1.4.0 by ZyokuP initialized.");
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        ServerAudioManager.init(event.getServer());
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ServerAudioManager.syncHudToPlayer(player);
        }
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        for (String cmd : new String[]{"minemusic", "minemusica"}) {
            dispatcher.register(
                Commands.literal(cmd)
                    .requires(src -> src.hasPermission(2))
                    .executes(ctx -> {
                        ServerPlayer player = ctx.getSource().getPlayerOrException();
                        MineMusicaNetwork.sendOpenGui(player);
                        return 1;
                    })
            );
        }
    }
}
