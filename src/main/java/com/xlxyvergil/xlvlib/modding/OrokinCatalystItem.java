package com.xlxyvergil.xlvlib.modding;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 奥罗金催化剂（{@code xlvlib:orokin_catalyst}）：泰辛工作台改装面板的催化材料。
 * 在面板中对当前武器消耗 1 个即可永久催化：改装容量上限 30 → 60（{@link ModdingCapacity}），
 * 状态由 {@code catalyzed} 标记永久保留，不可重复催化。
 *
 * <p>tooltip 功能说明取自 {@code item.xlvlib.orokin_catalyst.desc1..3} 语言键。</p>
 */
public class OrokinCatalystItem extends Item implements LibTooltipItem {

    public OrokinCatalystItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.literal(""));
        tooltip.add(Component.translatable("item.xlvlib.orokin_catalyst.desc1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.xlvlib.orokin_catalyst.desc2").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.xlvlib.orokin_catalyst.desc3").withStyle(ChatFormatting.GRAY));
    }
}
