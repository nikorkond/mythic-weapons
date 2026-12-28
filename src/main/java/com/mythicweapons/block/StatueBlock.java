package com.mythicweapons.block;

import com.google.common.collect.ImmutableMap;
import com.mythicweapons.GodScene;
import com.mythicweapons.HolyQuest;
import com.mythicweapons.HolyRealm;
import com.mythicweapons.LesserGod;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A god's statue in the Pantheon: one item, many blocks. The blocks are invisible and only hold the shape you bump
 * into; the anchor block's entity draws the whole statue (client/StatueRenderer). Unbreakable in survival like the
 * altars; in creative, breaking any part removes all of it.
 *
 * Local coordinates, looking out of the statue: x to its right, y up, z backwards (0 = the front row).
 */
public class StatueBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final IntegerProperty PART_X = IntegerProperty.create("part_x", 0, 2);
    public static final IntegerProperty PART_Y = IntegerProperty.create("part_y", 0, 4);
    public static final IntegerProperty PART_Z = IntegerProperty.create("part_z", 0, 2);

    private final String god;
    /** The pedestal is size x size blocks. */
    private final int size;
    private final int height;
    /** What is solid, in 1/16 block, 0 0 = the middle of the pedestal, the face towards -z. */
    private final List<AABB> solid;
    private final ImmutableMap<BlockState, VoxelShape> shapes;

    private StatueBlock(String god, int size, int height, List<AABB> solid) {
        super(Properties.of().mapColor(MapColor.QUARTZ).strength(-1f, 3600000f).noLootTable()
                .sound(SoundType.STONE).noOcclusion().pushReaction(PushReaction.BLOCK));
        this.god = god;
        this.size = size;
        this.height = height;
        this.solid = solid;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        this.shapes = getShapeForEachState(this::makeShape);
    }

    /** 3 blocks tall on a 2x2 pedestal; a player's figure 1.25 times bigger. */
    public static StatueBlock lesser(String god) {
        return new StatueBlock(god, 2, 3, List.of(new AABB(-16, 0, -16, 16, 8, 16),
                new AABB(-10, 8, -2.5, 10, 38, 2.5), new AABB(-5, 38, -5, 5, 48, 5)));
    }

    /** 5 blocks tall on a 3x3 pedestal, the arms spread wide; the figure is 2 times bigger. */
    public static StatueBlock main(String god) {
        return new StatueBlock(god, 3, 5, List.of(new AABB(-24, 0, -24, 24, 8, 24),
                new AABB(-8, 8, -4, 8, 56, 4), new AABB(-8, 56, -8, 8, 72, 8), new AABB(-32, 50, -4, 32, 56, 4)));
    }

    public String god() {
        return god;
    }

    public int size() {
        return size;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART_X, PART_Y, PART_Z);
    }

    // ---------- parts ----------

    /** (x, z) turned from a statue facing north to one facing the given way. */
    private static BlockPos turn(int x, int y, int z, Direction facing) {
        return switch (facing) {
            case EAST -> new BlockPos(-z, y, x);
            case SOUTH -> new BlockPos(-x, y, -z);
            case WEST -> new BlockPos(z, y, -x);
            default -> new BlockPos(x, y, z);
        };
    }

    /** The statue's boxes inside one part, in 1/16 block of that part, not turned yet. */
    private List<AABB> boxes(int x, int y, int z) {
        AABB cell = new AABB(0, 0, 0, 16, 16, 16).move(x * 16 - size * 8, y * 16, z * 16 - size * 8);
        if (x >= size || y >= height || z >= size) return List.of();
        return solid.stream().filter(cell::intersects).map(b -> b.intersect(cell).move(-cell.minX, -cell.minY, -cell.minZ)).toList();
    }

    private boolean hasPart(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && !boxes(x, y, z).isEmpty();
    }

    private VoxelShape makeShape(BlockState state) {
        VoxelShape shape = Shapes.empty();
        for (AABB b : boxes(state.getValue(PART_X), state.getValue(PART_Y), state.getValue(PART_Z))) {
            shape = Shapes.or(shape, switch (state.getValue(FACING)) {
                case EAST -> box(16 - b.maxZ, b.minY, b.minX, 16 - b.minZ, b.maxY, b.maxX);
                case SOUTH -> box(16 - b.maxX, b.minY, 16 - b.maxZ, 16 - b.minX, b.maxY, 16 - b.minZ);
                case WEST -> box(b.minZ, b.minY, 16 - b.maxX, b.maxZ, b.maxY, 16 - b.minX);
                default -> box(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
            });
        }
        return shape;
    }

    /** The part that draws the statue: the middle of a 3x3 pedestal, the front left block (seen from inside) of a 2x2 one. */
    public boolean isAnchor(BlockState state) {
        int middle = size == 3 ? 1 : 0;
        return state.getValue(PART_X) == middle && state.getValue(PART_Y) == 0 && state.getValue(PART_Z) == middle;
    }

    /** What to do with a part: its state and where it goes, from the part at pos. */
    private interface PartUse {
        boolean test(BlockPos pos, BlockState state);
    }

    /** Whether the test holds for every part of the statue that has this part at pos. */
    private boolean allParts(BlockPos pos, BlockState state, PartUse use) {
        int x0 = state.getValue(PART_X), y0 = state.getValue(PART_Y), z0 = state.getValue(PART_Z);
        for (int y = 0; y < height; y++) for (int x = 0; x < size; x++) for (int z = 0; z < size; z++) {
            if (hasPart(x, y, z) && !use.test(pos.offset(turn(x - x0, y - y0, z - z0, state.getValue(FACING))),
                    state.setValue(PART_X, x).setValue(PART_Y, y).setValue(PART_Z, z))) return false;
        }
        return true;
    }

    // ---------- placing and removing ----------

    /** The clicked block is the middle of the front row, the statue looks at the player. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState state = defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite())
                .setValue(PART_X, size == 3 ? 1 : 0);
        Level level = ctx.getLevel();
        CollisionContext who = ctx.getPlayer() == null ? CollisionContext.empty() : CollisionContext.of(ctx.getPlayer());
        boolean free = allParts(ctx.getClickedPos(), state, (pos, part) -> level.isInWorldBounds(pos)
                && level.getWorldBorder().isWithinBounds(pos)
                && level.getBlockState(pos).canBeReplaced(ctx) && level.isUnobstructed(part, pos, who));
        if (free) return state;
        Player player = ctx.getPlayer();
        if (level.isClientSide && player != null) {
            player.displayClientMessage(Component.translatable("message.mythicweapons.statue.no_room", size, size, height), true);
        }
        return null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (level.isClientSide) return;
        // no shape updates yet: a part whose neighbour is still missing would remove itself
        allParts(pos, state, (at, part) -> {
            if (!at.equals(pos)) level.setBlock(at, part, UPDATE_ALL | UPDATE_KNOWN_SHAPE);
            return true;
        });
    }

    /** A part goes when the part next to it is gone, so removing one removes the whole statue. */
    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
            if (Math.abs(x) + Math.abs(y) + Math.abs(z) != 1 || !turn(x, y, z, state.getValue(FACING)).equals(new BlockPos(side.getNormal()))) continue;
            int px = state.getValue(PART_X) + x, py = state.getValue(PART_Y) + y, pz = state.getValue(PART_Z) + z;
            if (hasPart(px, py, pz) && neighbour != state.setValue(PART_X, px).setValue(PART_Y, py).setValue(PART_Z, pz)) {
                return Blocks.AIR.defaultBlockState();
            }
        }
        return state;
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE || state.getValue(PART_X) >= size) return state;
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING))).setValue(PART_X, size - 1 - state.getValue(PART_X));
    }

    /** The god comes in your next sleep (Prophecy) if he has something new to say, or speaks from the stone. */
    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        LesserGod lesser = LesserGod.byId(god);
        if (size != 3 && lesser == null || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) {
            if (com.mythicweapons.BloodRingEvent.hasBlood(p)) com.mythicweapons.item.HolyWaterItem.refused(p);
            else if (lesser != null) GodScene.talk(p, pos, lesser);
            else if (p.getItemInHand(hand).is(net.minecraft.world.item.Items.GLASS_BOTTLE)) com.mythicweapons.item.HolyWaterItem.fill(p, pos, p.getItemInHand(hand));
            else HolyRealm.talk(p, pos, HolyQuest.God.THE_HOLY);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // ---------- looks ----------

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shapes.get(state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isAnchor(state) ? new StatueBlockEntity(pos, state) : null;
    }
}
