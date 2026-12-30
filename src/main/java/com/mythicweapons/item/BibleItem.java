package com.mythicweapons.item;

import com.mythicweapons.Bible;
import com.mythicweapons.BibleSkills;
import com.mythicweapons.block.StatueBlock;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** The Bible: right click opens its menu, with Shift it uses a great power (BibleMiracles); on a statue of the Pantheon that god's upgrades, with Shift it chooses the god (Bible). */
public class BibleItem extends Item {
    public BibleItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.RARE));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer p) {
            if (p.isSecondaryUseActive()) Bible.power(p);
            else Bible.open(p);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    /** Before the statue itself is asked (it would begin to talk), and with Shift too. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        if (!(level.getBlockState(context.getClickedPos()).getBlock() instanceof StatueBlock statue)) return InteractionResult.PASS;
        int god = BibleSkills.GODS.indexOf(statue.god());
        if (god < 0) return InteractionResult.PASS;
        if (context.getPlayer() instanceof ServerPlayer p) Bible.statue(p, context.getClickedPos(), god, p.isSecondaryUseActive());
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.mythicweapons.bible.look").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        for (String line : new String[] {"open", "statue", "choose", "power"}) tooltip.add(Component.translatable("item.mythicweapons.bible." + line).withStyle(ChatFormatting.GRAY));
    }
}
