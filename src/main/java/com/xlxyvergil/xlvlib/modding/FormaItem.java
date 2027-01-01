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
 * Forma（{@code xlvlib:forma}）：泰辛工作台改装面板的极化材料。
 * 在面板中为空改装槽设置一个极性（{@link ModdingPolarity#SELECTABLE_COUNT} 种有效极性，不含 none），
 * 每个空槽消耗 1 个；槽内已有改装件时需先卸下，设置成相同极性不消耗。
 * 极性结算口径见 {@link ModdingCapacity}：同极性 ceil(base × 50%)、异极性 ceil(base × 125%)。
 *
 * <p>tooltip 功能说明取自 {@code item.xlvlib.forma.desc1..3} 语言键。</p>
 */
public class FormaItem extends Item implements LibTooltipItem {

    public FormaItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.literal(""));
        tooltip.add(Component.translatable("item.xlvlib.forma.desc1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.xlvlib.forma.desc2").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.xlvlib.forma.desc3").withStyle(ChatFormatting.GRAY));
    }
}
