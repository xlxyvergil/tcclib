package com.xlxyvergil.xlvlib.riftsilver;

import com.xlxyvergil.xlvlib.modding.LibTooltipItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class RiftSilverItem extends Item implements LibTooltipItem {
    public RiftSilverItem(Properties properties) { super(properties.stacksTo(64)); }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, java.util.List<Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.xlvlib.rift_silver.usage"));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.sidedSuccess(held, true);
        ItemStack prize = RiftSilverEntries.INSTANCE.draw(player.getRandom());
        if (prize.isEmpty()) {
            player.displayClientMessage(Component.translatable("item.xlvlib.rift_silver.empty").withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.sidedSuccess(held, false);
        }
        player.getInventory().placeItemBackInInventory(prize);
        held.shrink(1);
        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResultHolder.sidedSuccess(held, false);
    }
}
