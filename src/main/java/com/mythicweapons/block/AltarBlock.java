package com.mythicweapons.block;

import com.mythicweapons.AltarRitual;
import com.mythicweapons.Fx;
import com.mythicweapons.item.WeaponTheme;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A weapon's altar: right click with the offering in your inventory to start the ritual that creates the
 * weapon (see AltarRitual). Works once: the altar crumbles after the ritual. Unbreakable outside creative
 * mode, so it can only be used up, not mined.
 */
public class AltarBlock extends Block implements EntityBlock {
    /** count x item taken from the player's inventory when the ritual starts. */
    public record Offering(Supplier<Item> item, int count) {}

    private static final VoxelShape SHAPE = Shapes.or(
            box(0, 0, 0, 16, 4, 16), box(2, 4, 2, 14, 6, 14), box(4, 6, 4, 12, 11, 12), box(1, 11, 1, 15, 14, 15));

    private final String weaponId;
    private final Supplier<Item> result;
    private final List<Offering> offerings;

    public AltarBlock(String weaponId, Supplier<Item> result, List<Offering> offerings) {
        super(Properties.of().mapColor(MapColor.STONE).strength(-1f, 3600000f).noLootTable()
                .sound(SoundType.DEEPSLATE_BRICKS).lightLevel(s -> 7).noOcclusion().pushReaction(PushReaction.BLOCK));
        this.weaponId = weaponId;
        this.result = result;
        this.offerings = offerings;
    }

    public String getWeaponId() {
        return weaponId;
    }

    public Item getResult() {
        return result.get();
    }

    public List<Offering> getOfferings() {
        return offerings;
    }

    public static Component describe(Offering o) {
        return Component.literal(o.count() + "× ").append(o.item().get().getDescription());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AltarBlockEntity(pos, state);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                 BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        AltarRitual.tryStart((ServerLevel) level, pos, (ServerPlayer) player, this);
        return InteractionResult.CONSUME;
    }

    /** Client: the weapon's colour drifting up from the plate, now and then an enchanting glyph. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        WeaponTheme t = WeaponTheme.of(weaponId);
        for (int i = 0; i < 2; i++) {
            double x = pos.getX() + 0.15 + random.nextDouble() * 0.7, z = pos.getZ() + 0.15 + random.nextDouble() * 0.7;
            level.addParticle(Fx.dust(random.nextBoolean() ? t.accent() : t.light(), 0.6f),
                    x, pos.getY() + 0.9, z, 0, 0.02, 0);
        }
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.6, pos.getZ() + 0.5,
                    random.nextDouble() - 0.5, -0.8, random.nextDouble() - 0.5);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tip, TooltipFlag flag) {
        WeaponTheme t = WeaponTheme.of(weaponId);
        tip.add(Component.translatable("tooltip.mythicweapons.altar.creates", result.get().getDescription())
                .withStyle(s -> s.withColor(t.title())));
        tip.add(Component.translatable("tooltip.mythicweapons.altar.offering").withStyle(ChatFormatting.GRAY));
        for (Offering o : offerings) {
            tip.add(Component.literal("  ").append(describe(o)).withStyle(ChatFormatting.WHITE));
        }
        tip.add(Component.translatable("tooltip.mythicweapons.altar.use").withStyle(ChatFormatting.DARK_GRAY));
        tip.add(Component.translatable("tooltip.mythicweapons.altar.once").withStyle(ChatFormatting.DARK_RED));
    }
}
