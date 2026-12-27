package com.mythicweapons;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * {@code /mythicweapons run event:blood_ring [player]}: starts the Blood Ring event for a player (yourself if none given).
 * The player hears whispers and reads lines about murder, betrayal and sin for a minute, see {@link BloodRingEvent}.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class EventCommand {
    private EventCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(MythicWeapons.MOD_ID)
                .requires(src -> src.hasPermission(2))
                // the last wearer's diary (given with the ring), to read it without the event
                .then(Commands.literal("diary").executes(ctx -> {
                    ctx.getSource().getPlayerOrException().getInventory().placeItemBackInInventory(RingHints.diary());
                    return 1;
                }))
                // kids mode: whoever the ring demands dead keeps their items (KidsMode)
                .then(Commands.literal("kidsmode")
                        .executes(ctx -> kidsMode(ctx.getSource(), null))
                        .then(Commands.literal("on").executes(ctx -> kidsMode(ctx.getSource(), true)))
                        .then(Commands.literal("off").executes(ctx -> kidsMode(ctx.getSource(), false))))
                .then(Commands.literal("run")
                        .then(Commands.literal("event:blood_ring")
                                .executes(ctx -> bloodRing(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> bloodRing(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
                        // the Purge for a ring wearer, as if they had killed the given player (themselves if none): for testing alone
                        .then(Commands.literal("event:purge")
                                .executes(ctx -> purge(ctx.getSource(), ctx.getSource().getPlayerOrException(), ctx.getSource().getPlayerOrException()))
                                .then(Commands.argument("victim", EntityArgument.player())
                                        .executes(ctx -> purge(ctx.getSource(), ctx.getSource().getPlayerOrException(), EntityArgument.getPlayer(ctx, "victim")))))));
    }

    private static int kidsMode(CommandSourceStack src, Boolean value) {
        if (value != null) KidsMode.set(src.getServer(), value);
        boolean on = KidsMode.on(src.getServer());
        src.sendSuccess(() -> Component.translatable(on ? "message.mythicweapons.kids_mode.on" : "message.mythicweapons.kids_mode.off"), value != null);
        return on ? 1 : 0;
    }

    private static int purge(CommandSourceStack src, ServerPlayer wearer, ServerPlayer victim) {
        if (!Purge.startByCommand(wearer, victim)) {
            src.sendFailure(Component.translatable("message.mythicweapons.event.purge_failed"));
            return 0;
        }
        src.sendSuccess(() -> Component.translatable("message.mythicweapons.event.started", "purge", wearer.getDisplayName()), true);
        return 1;
    }

    private static int bloodRing(CommandSourceStack src, ServerPlayer player) throws CommandSyntaxException {
        BloodRingEvent.start(player);
        src.sendSuccess(() -> Component.translatable("message.mythicweapons.event.started", "blood_ring", player.getDisplayName()), true);
        return 1;
    }
}
