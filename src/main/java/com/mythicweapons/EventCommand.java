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
        // meeting a lesser god, as if they had clicked his statue for the first time: run event:kairos, event:xiuhtecuhtli
        for (LesserGod god : LesserGod.values()) {
            dispatcher.register(Commands.literal(MythicWeapons.MOD_ID).requires(src -> src.hasPermission(2)).then(Commands.literal("run")
                    .then(Commands.literal("event:" + god.id)
                            .executes(ctx -> meet(ctx.getSource(), ctx.getSource().getPlayerOrException(), god))
                            .then(Commands.argument("player", EntityArgument.player())
                                    .executes(ctx -> meet(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), god))))));
        }
        dispatcher.register(Commands.literal(MythicWeapons.MOD_ID)
                .requires(src -> src.hasPermission(2))
                // the last wearer's diary (given with the ring), to read it without the event
                .then(Commands.literal("diary").executes(ctx -> {
                    ctx.getSource().getPlayerOrException().getInventory().placeItemBackInInventory(RingHints.diary());
                    return 1;
                }))
                // the False God's orders, for testing: give order 1-3 now, or count the current one as done
                .then(Commands.literal("quest")
                        .then(Commands.argument("order", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 3))
                                .executes(ctx -> quest(ctx.getSource(), ctx.getSource().getPlayerOrException(),
                                        com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "order")))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> quest(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"),
                                                com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "order")))))
                        .then(Commands.literal("done")
                                .executes(ctx -> quest(ctx.getSource(), ctx.getSource().getPlayerOrException(), 0))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> quest(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), 0)))))
                // the Pantheon gods' orders, for testing: from the beginning, or the current ones are done
                .then(Commands.literal("holy")
                        .then(Commands.literal("reset").executes(ctx -> holy(ctx.getSource(), true)))
                        .then(Commands.literal("done").executes(ctx -> holy(ctx.getSource(), false)))
                        .then(rank()))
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
                        // the Golden Cross's scene: with nobody, only to see it, or on a player for real (it takes half of their health)
                        .then(Commands.literal("event:cross")
                                .executes(ctx -> cross(ctx.getSource(), null))
                                .then(Commands.argument("victim", EntityArgument.player())
                                        .executes(ctx -> cross(ctx.getSource(), EntityArgument.getPlayer(ctx, "victim")))))
                        // the prophecy, at their next sleep: a dream of THE HOLY, then the Pantheon's coordinates on the screen for 20 s
                        .then(Commands.literal("event:prophecy")
                                .then(Commands.argument("pantheon", net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos())
                                        .executes(ctx -> prophecy(ctx.getSource(), ctx.getSource().getPlayerOrException(), net.minecraft.commands.arguments.coordinates.BlockPosArgument.getBlockPos(ctx, "pantheon")))
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(ctx -> prophecy(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), net.minecraft.commands.arguments.coordinates.BlockPosArgument.getBlockPos(ctx, "pantheon"))))))
                        // the Purge for a ring wearer, as if they had killed the given player (themselves if none): for testing alone
                        .then(Commands.literal("event:purge")
                                .executes(ctx -> purge(ctx.getSource(), ctx.getSource().getPlayerOrException(), ctx.getSource().getPlayerOrException()))
                                .then(Commands.argument("victim", EntityArgument.player())
                                        .executes(ctx -> purge(ctx.getSource(), ctx.getSource().getPlayerOrException(), EntityArgument.getPlayer(ctx, "victim")))))));
    }

    /** holy rank <rank> [player]: exactly this rank, with its reward (Rank). */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> rank() {
        var command = Commands.literal("rank");
        for (Rank rank : Rank.values()) {
            command.then(Commands.literal(rank.id())
                    .executes(ctx -> rank(ctx.getSource(), ctx.getSource().getPlayerOrException(), rank))
                    .then(Commands.argument("player", EntityArgument.player()).executes(ctx -> rank(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), rank))));
        }
        return command;
    }

    private static int rank(CommandSourceStack src, ServerPlayer p, Rank rank) {
        Rank.set(p, rank);
        src.sendSuccess(() -> Component.translatable("message.mythicweapons.rank.set", p.getGameProfile().getName(), rank.title()), true);
        return 1;
    }

    private static int cross(CommandSourceStack src, ServerPlayer victim) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        if (!p.getMainHandItem().is(ModItems.goldenCross())) {
            src.sendFailure(Component.translatable("message.mythicweapons.cross.need"));
            return 0;
        }
        return victim != p && CrossScene.start(p, victim) ? 1 : 0;
    }

    private static int prophecy(CommandSourceStack src, ServerPlayer p, net.minecraft.core.BlockPos pantheon) {
        if (!Prophecy.start(p, pantheon)) {
            src.sendFailure(Component.translatable("message.mythicweapons.event.prophecy_failed", p.getDisplayName()));
            return 0;
        }
        src.sendSuccess(() -> Component.translatable("message.mythicweapons.event.prophecy_waiting", p.getDisplayName()), true);
        return 1;
    }

    private static int meet(CommandSourceStack src, ServerPlayer p, LesserGod god) {
        if (!GodScene.start(p, god)) {
            src.sendFailure(Component.translatable("message.mythicweapons.event.meet_failed", p.getDisplayName(), Component.translatable("entity.mythicweapons." + god.id)));
            return 0;
        }
        src.sendSuccess(() -> Component.translatable("message.mythicweapons.event.started", god.id, p.getDisplayName()), true);
        return 1;
    }

    private static int holy(CommandSourceStack src, boolean reset) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        if (reset) HolyQuest.reset(p);
        else if (!HolyQuest.finish(p)) {
            src.sendFailure(Component.translatable("message.mythicweapons.holy_quest.none"));
            return 0;
        }
        if (reset) src.sendSuccess(() -> Component.translatable("message.mythicweapons.holy_quest.reset"), false);
        return 1;
    }

    /** order 1-3: give it; 0: the current one is done. */
    private static int quest(CommandSourceStack src, ServerPlayer p, int order) {
        boolean ok = order == 0 ? FalseGod.finishOrder(p) : FalseGod.giveOrder(p, order);
        if (!ok) {
            src.sendFailure(Component.translatable(order == 0 ? "message.mythicweapons.quest.no_order" : "message.mythicweapons.quest.no_ring"));
            return 0;
        }
        src.sendSuccess(() -> order == 0
                ? Component.translatable("message.mythicweapons.quest.done", p.getDisplayName())
                : Component.translatable("message.mythicweapons.quest.given", order, p.getDisplayName()), true);
        return 1;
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
