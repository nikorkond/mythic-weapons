package com.mythicweapons;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The mod's commands for operators, {@code /mw} or, the same, {@code /mythicweapons}:
 * <ul>
 * <li>{@code start ring|purge|dream|cross|kairos|xiuhtecuhtli|nestis|alyg|diary [player]}: something happens now
 * <li>{@code quest 1|2|3|done|new|reset [player]}: the gods' orders and the quests of the Bible, for testing
 * <li>{@code rank <rank> [player]}
 * <li>{@code bible <level> [player]}: this level of the Bible, for testing
 * <li>{@code kidsmode [on|off]}
 * <li>{@code save}: see {@link StructureCommand}
 * </ul>
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class EventCommand {
    /** Both names of the command. Each gets a whole tree of its own. */
    static final String[] NAMES = {"mw", MythicWeapons.MOD_ID};

    private EventCommand() {}

    /** What a branch does with the player it was given (whoever typed it, if none). */
    private interface Action {
        int run(CommandContext<CommandSourceStack> ctx, ServerPlayer player) throws CommandSyntaxException;
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        for (String name : NAMES) {
            event.getDispatcher().register(Commands.literal(name)
                    .requires(src -> src.hasPermission(2))
                    .then(start())
                    .then(quest())
                    .then(rank())
                    .then(Commands.literal("bible").then(Commands.argument("level", IntegerArgumentType.integer(1, Bible.MAX_LEVEL))
                            .executes(ctx -> bible(ctx, ctx.getSource().getPlayerOrException()))
                            .then(player(EventCommand::bible))))
                    // kids mode: whoever the ring demands dead keeps their items (KidsMode)
                    .then(Commands.literal("kidsmode")
                            .executes(ctx -> kidsMode(ctx.getSource(), null))
                            .then(Commands.literal("on").executes(ctx -> kidsMode(ctx.getSource(), true)))
                            .then(Commands.literal("off").executes(ctx -> kidsMode(ctx.getSource(), false)))));
        }
    }

    /** name [player] */
    private static LiteralArgumentBuilder<CommandSourceStack> forPlayer(String name, Action action) {
        return Commands.literal(name)
                .executes(ctx -> action.run(ctx, ctx.getSource().getPlayerOrException()))
                .then(player(action));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, EntitySelector> player(Action action) {
        return Commands.argument("player", EntityArgument.player()).executes(ctx -> action.run(ctx, EntityArgument.getPlayer(ctx, "player")));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> start() {
        var start = Commands.literal("start")
                .then(forPlayer("ring", (ctx, p) -> bloodRing(ctx.getSource(), p)))
                // the Purge for a ring wearer, as if they had killed the given player (themselves if none): for testing alone
                .then(forPlayer("purge", (ctx, victim) -> purge(ctx.getSource(), ctx.getSource().getPlayerOrException(), victim)))
                // the prophecy, at their next sleep: a dream of THE HOLY, then the Pantheon's coordinates on the screen for 20 s;
                // the coordinates are needed only once, the world remembers them
                .then(forPlayer("dream", (ctx, p) -> prophecy(ctx.getSource(), p, null))
                        .then(Commands.argument("pantheon", BlockPosArgument.blockPos())
                                .executes(ctx -> prophecy(ctx.getSource(), ctx.getSource().getPlayerOrException(), BlockPosArgument.getBlockPos(ctx, "pantheon")))
                                .then(player((ctx, p) -> prophecy(ctx.getSource(), p, BlockPosArgument.getBlockPos(ctx, "pantheon"))))))
                // the Golden Cross's scene: with nobody, only to see it, or on a player for real (it takes half of their health)
                .then(Commands.literal("cross")
                        .executes(ctx -> cross(ctx.getSource(), null))
                        .then(player((ctx, victim) -> cross(ctx.getSource(), victim))))
                // the last wearer's diary (it comes with the ring), to read it without the event
                .then(forPlayer("diary", (ctx, p) -> diary(ctx.getSource(), p)));
        // meeting a lesser god at once, without the dream
        for (LesserGod god : LesserGod.values()) start.then(forPlayer(god.id, (ctx, p) -> meet(ctx.getSource(), p, god)));
        return start;
    }

    /** 1-3: the False God's order N; done: whatever they have to do now is done; new: other quests in the Bible; reset: the Pantheon from the beginning. */
    private static LiteralArgumentBuilder<CommandSourceStack> quest() {
        var quest = Commands.literal("quest");
        for (int n = 1; n <= 3; n++) {
            int order = n;
            quest.then(forPlayer(String.valueOf(n), (ctx, p) -> giveOrder(ctx.getSource(), p, order)));
        }
        return quest.then(forPlayer("done", (ctx, p) -> finishOrder(ctx.getSource(), p)))
                .then(forPlayer("new", (ctx, p) -> newQuests(ctx.getSource(), p)))
                .then(forPlayer("reset", (ctx, p) -> resetPantheon(ctx.getSource(), p)));
    }

    /** rank <rank> [player]: exactly this rank, with its reward (Rank). */
    private static LiteralArgumentBuilder<CommandSourceStack> rank() {
        var command = Commands.literal("rank");
        for (Rank rank : Rank.values()) command.then(forPlayer(rank.id(), (ctx, p) -> rank(ctx.getSource(), p, rank)));
        return command;
    }

    private static int rank(CommandSourceStack src, ServerPlayer p, Rank rank) {
        Rank.set(p, rank);
        src.sendSuccess(() -> Component.translatable("message.mythicweapons.rank.set", p.getGameProfile().getName(), rank.title()), true);
        return 1;
    }

    private static int bible(CommandContext<CommandSourceStack> ctx, ServerPlayer p) {
        int level = IntegerArgumentType.getInteger(ctx, "level"), points = Bible.setLevel(p, level);
        ctx.getSource().sendSuccess(() -> Component.translatable("message.mythicweapons.bible.level", p.getDisplayName(), level, points), true);
        return level;
    }

    private static int cross(CommandSourceStack src, ServerPlayer victim) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        if (!p.getMainHandItem().is(ModItems.goldenCross())) {
            src.sendFailure(Component.translatable("message.mythicweapons.cross.need"));
            return 0;
        }
        return victim != p && CrossScene.start(p, victim) ? 1 : 0;
    }

    private static int prophecy(CommandSourceStack src, ServerPlayer p, BlockPos given) {
        WorldData data = WorldData.of(src.getServer());
        if (given != null) data.setPantheon(given);
        BlockPos pantheon = data.pantheon();
        if (pantheon == null) {
            src.sendFailure(Component.translatable("message.mythicweapons.event.prophecy_where"));
            return 0;
        }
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

    private static int diary(CommandSourceStack src, ServerPlayer p) {
        p.getInventory().placeItemBackInInventory(RingHints.diary());
        src.sendSuccess(() -> Component.translatable("message.mythicweapons.event.started", "diary", p.getDisplayName()), true);
        return 1;
    }

    private static int giveOrder(CommandSourceStack src, ServerPlayer p, int order) {
        if (!FalseGod.giveOrder(p, order)) {
            src.sendFailure(Component.translatable("message.mythicweapons.quest.no_ring"));
            return 0;
        }
        src.sendSuccess(() -> Component.translatable("message.mythicweapons.quest.given", order, p.getDisplayName()), true);
        return 1;
    }

    /** Those with the blood serve the False God, everyone else the gods of the Pantheon. */
    private static int finishOrder(CommandSourceStack src, ServerPlayer p) {
        boolean blood = BloodRingEvent.hasBlood(p);
        if (!(blood ? FalseGod.finishOrder(p) : HolyQuest.finish(p) | BibleQuests.finish(p))) {
            src.sendFailure(blood ? Component.translatable("message.mythicweapons.quest.no_order")
                    : Component.translatable("message.mythicweapons.holy_quest.none", p.getDisplayName()));
            return 0;
        }
        src.sendSuccess(() -> Component.translatable(blood ? "message.mythicweapons.quest.done" : "message.mythicweapons.holy_quest.finished", p.getDisplayName()), true);
        return 1;
    }

    private static int newQuests(CommandSourceStack src, ServerPlayer p) {
        if (!BibleQuests.renew(p)) {
            src.sendFailure(Component.translatable("message.mythicweapons.bible.none", p.getDisplayName()));
            return 0;
        }
        src.sendSuccess(() -> Component.translatable("message.mythicweapons.bible.new_quests", p.getDisplayName()), true);
        return 1;
    }

    private static int resetPantheon(CommandSourceStack src, ServerPlayer p) {
        HolyQuest.reset(p);
        Bible.forget(p);
        src.sendSuccess(() -> Component.translatable("message.mythicweapons.holy_quest.reset", p.getDisplayName()), true);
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

    private static int bloodRing(CommandSourceStack src, ServerPlayer player) {
        BloodRingEvent.start(player);
        src.sendSuccess(() -> Component.translatable("message.mythicweapons.event.started", "ring", player.getDisplayName()), true);
        return 1;
    }
}
