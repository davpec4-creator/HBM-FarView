package com.hbmfarview.client;

import com.hbmfarview.HbmFarView;
import com.hbmfarview.cloud.CloudWeather;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;

/**
 * Client commands:
 * /farview config opens the same config screen as the button in the mod list.
 * /farview weather fallout|rain|smog puts a fallout, rain or smog group over the player, /farview weather clear removes
 * the groups. These only change the clouds this player sees.
 * /farview test coaldust|asbestos [seconds] shows the breathing effects, for example "/farview test coaldust 5s".
 * test and weather are only offered to players with cheat rights; without them only config is left.
 */
@EventBusSubscriber(modid = HbmFarView.MOD_ID, value = Dist.CLIENT)
public final class FarViewCommand {
    private static final int DEFAULT_TEST_SECONDS = 5;
    private static final int MAX_TEST_SECONDS = 600;
    private static final int CHEAT_LEVEL = 2;

    private FarViewCommand() {
    }

    @SubscribeEvent
    public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("farview")
                .then(Commands.literal("config").executes(context -> {
                    openConfig();
                    return 1;
                }))
                .then(Commands.literal("test")
                        .requires(FarViewCommand::canCheat)
                        .then(Commands.literal("coaldust")
                                .executes(context -> test(context, true, DEFAULT_TEST_SECONDS))
                                .then(Commands.argument("seconds", StringArgumentType.word())
                                        .executes(context -> test(context, true, seconds(context)))))
                        .then(Commands.literal("asbestos")
                                .executes(context -> test(context, false, DEFAULT_TEST_SECONDS))
                                .then(Commands.argument("seconds", StringArgumentType.word())
                                        .executes(context -> test(context, false, seconds(context))))))
                .then(Commands.literal("weather")
                        .requires(FarViewCommand::canCheat)
                        .then(Commands.literal("fallout").executes(context -> spawn(context, CloudWeather.FALLOUT, "fallout")))
                        .then(Commands.literal("rain").executes(context -> spawn(context, CloudWeather.RAIN, "rain")))
                        .then(Commands.literal("smog").executes(context -> spawn(context, CloudWeather.SMOG, "smog")))
                        .then(Commands.literal("clear").executes(context -> {
                            CloudWeather.clearGroups();
                            reply(context, "clear");
                            return 1;
                        }))));
    }

    /** test and weather are only for players who may use cheats (operators, or cheats on in single player). */
    private static boolean canCheat(CommandSourceStack source) {
        return source.hasPermission(CHEAT_LEVEL);
    }

    private static int test(CommandContext<CommandSourceStack> context, boolean coal, int seconds) {
        if (seconds <= 0) {
            context.getSource().sendFailure(Component.translatable("hbm_farview.command.test.seconds"));
            return 0;
        }
        BreathEffects.test(coal, seconds);
        context.getSource().sendSuccess(() -> Component.translatable("hbm_farview.command.test." + (coal ? "coaldust" : "asbestos"), seconds), false);
        return 1;
    }

    /** Accepts "5" or "5s". */
    private static int seconds(CommandContext<CommandSourceStack> context) {
        String text = StringArgumentType.getString(context, "seconds");
        if (text.endsWith("s")) {
            text = text.substring(0, text.length() - 1);
        }
        try {
            return Math.min(MAX_TEST_SECONDS, Integer.parseInt(text));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static int spawn(CommandContext<CommandSourceStack> context, int type, String name) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return 0;
        }
        CloudWeather.spawnOverPlayer(type, player.getX(), player.getZ());
        reply(context, name);
        return 1;
    }

    private static void reply(CommandContext<CommandSourceStack> context, String name) {
        context.getSource().sendSuccess(() -> Component.translatable("hbm_farview.command.weather." + name), false);
    }

    private static void openConfig() {
        Minecraft minecraft = Minecraft.getInstance();
        // The chat closes after the command, so the screen is opened one step later.
        ModList.get().getModContainerById(HbmFarView.MOD_ID).ifPresent(container ->
                minecraft.tell(() -> minecraft.setScreen(new ConfigurationScreen(container, null))));
    }
}
