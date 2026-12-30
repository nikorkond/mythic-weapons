package com.mythicweapons;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

/**
 * {@code /mw save <from> <to> <name> [entities]}: saves a structure of any size (the structure
 * block stops at 48 per side) as {@code mythicweapons:<name>}. Structure voids are skipped, like the
 * structure block does. The file goes to the world's {@code generated/} folder, so {@code /place template}
 * uses it at once, and, in the development game, also to {@code src/main/resources/data/mythicweapons/structures/}.
 */
@Mod.EventBusSubscriber(modid = MythicWeapons.MOD_ID)
public final class StructureCommand {
    /** Guard against a typo in the coordinates freezing the server. */
    private static final int MAX_SIDE = 512;
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    private StructureCommand() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        for (String name : EventCommand.NAMES) register(event.getDispatcher(), name);
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher, String command) {
        dispatcher.register(Commands.literal(command)
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("save")
                        .then(Commands.argument("from", BlockPosArgument.blockPos())
                                .then(Commands.argument("to", BlockPosArgument.blockPos())
                                        .then(Commands.argument("name", StringArgumentType.word())
                                                .executes(ctx -> save(ctx, false))
                                                .then(Commands.argument("entities", BoolArgumentType.bool())
                                                        .executes(ctx -> save(ctx, BoolArgumentType.getBool(ctx, "entities")))))))));
    }

    private static int save(CommandContext<CommandSourceStack> ctx, boolean entities) {
        CommandSourceStack src = ctx.getSource();
        BlockPos a = BlockPosArgument.getBlockPos(ctx, "from");
        BlockPos b = BlockPosArgument.getBlockPos(ctx, "to");
        String name = StringArgumentType.getString(ctx, "name");

        ResourceLocation id;
        try {
            id = new ResourceLocation(MythicWeapons.MOD_ID, name);
        } catch (RuntimeException e) {
            src.sendFailure(Component.translatable("message.mythicweapons.save.bad_name", name));
            return 0;
        }

        BlockPos min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        BlockPos size = new BlockPos(Math.abs(a.getX() - b.getX()) + 1, Math.abs(a.getY() - b.getY()) + 1, Math.abs(a.getZ() - b.getZ()) + 1);
        if (size.getX() > MAX_SIDE || size.getY() > MAX_SIDE || size.getZ() > MAX_SIDE) {
            src.sendFailure(Component.translatable("message.mythicweapons.save.too_big", MAX_SIDE));
            return 0;
        }

        ServerLevel level = src.getLevel();
        StructureTemplateManager manager = level.getStructureManager();
        StructureTemplate template = manager.getOrCreate(id);
        template.fillFromWorld(level, min, size, entities, Blocks.STRUCTURE_VOID);
        template.setAuthor(src.getTextName());
        if (!manager.save(id)) {
            src.sendFailure(Component.translatable("message.mythicweapons.save.failed", id.toString()));
            return 0;
        }

        String sizeText = size.getX() + "×" + size.getY() + "×" + size.getZ();
        src.sendSuccess(() -> Component.translatable("message.mythicweapons.save.done", id.toString(), sizeText), true);

        // Development game: the run folder sits inside the project, so the file can go straight into the mod.
        Path sources = FMLPaths.GAMEDIR.get().toAbsolutePath().getParent()
                .resolve("src/main/resources/data").resolve(MythicWeapons.MOD_ID).resolve("structures");
        if (Files.isDirectory(sources)) {
            Path file = sources.resolve(name + ".nbt");
            try {
                NbtIo.writeCompressed(template.save(new CompoundTag()), file.toFile());
                src.sendSuccess(() -> Component.translatable("message.mythicweapons.save.project", file.toString()), false);
            } catch (IOException e) {
                LOGGER.error("Could not write {}", file, e);
                src.sendFailure(Component.translatable("message.mythicweapons.save.failed", file.toString()));
            }
        }
        return 1;
    }
}
