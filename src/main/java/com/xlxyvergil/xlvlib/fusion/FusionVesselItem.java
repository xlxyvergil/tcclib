package com.xlxyvergil.xlvlib.fusion;

import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.modding.LibTooltipItem;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * 融合容器（内融核心承载物品，XLVLib 公共道具 {@code xlvlib:fusion_vessel}）：纯粹的数值存储物品，
 * 保存一个内融核心数量（NBT {@code xlvlib_fusion_count}）。数值从泰辛工作台的「强化」页由工作台池灌入，
 * 在「出售」页卖掉容器时倒回池。容量由 {@link EngineSettings.Provider#fusionVesselCapacity()} 提供。
 *
 * <p>1.21.1：自定义 NBT 收在 {@code minecraft:custom_data} 组件（统一经 {@link ItemNbtHelper} 读写）。</p>
 */
public class FusionVesselItem extends Item implements LibTooltipItem {

    public static final String TAG_COUNT = "xlvlib_fusion_count";

    public FusionVesselItem(Properties properties) {
        super(properties);
    }

    /** 融合容器容量上限（经 {@link EngineSettings} 读取，默认 655200）。 */
    public static int getCapacity() {
        try {
            return Math.max(1, EngineSettings.provider().fusionVesselCapacity());
        } catch (RuntimeException exception) {
            return 655200;
        }
    }

    public static int getFusionCount(ItemStack stack) {
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        if (!tag.contains(TAG_COUNT)) {
            return 0;
        }
        return Math.max(0, Math.min(tag.getInt(TAG_COUNT), getCapacity()));
    }

    public static void setFusionCount(ItemStack stack, int count) {
        ItemNbtHelper.updateTag(stack, tag -> tag.putInt(TAG_COUNT, Math.max(0, Math.min(count, getCapacity()))));
    }

    /** 入账到容器：返回实际存入量（受容量封顶）。 */
    public static int deposit(ItemStack stack, int amount) {
        if (stack.isEmpty() || amount <= 0) {
            return 0;
        }
        int current = getFusionCount(stack);
        int accepted = Math.min(amount, Math.max(0, getCapacity() - current));
        if (accepted > 0) {
            setFusionCount(stack, current + accepted);
        }
        return accepted;
    }

    /** 从容器扣除：不足返回 0 且不修改。 */
    public static int withdraw(ItemStack stack, int amount) {
        if (stack.isEmpty() || amount <= 0) {
            return 0;
        }
        int current = getFusionCount(stack);
        int taken = Math.min(amount, current);
        if (taken > 0) {
            setFusionCount(stack, current - taken);
        }
        return taken;
    }

    // 耐久条（= 存储进度条）

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getFusionCount(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        int count = getFusionCount(stack);
        int capacity = getCapacity();
        if (capacity <= 0) {
            return 0;
        }
        return Math.round(count * 13.0f / capacity);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        int capacity = getCapacity();
        float progress = capacity <= 0 ? 0.0f : (float) getFusionCount(stack) / capacity;
        int r = Math.min(255, Math.round(255 * (2 - progress * 2)));
        int g = Math.min(255, Math.round(255 * progress * 2));
        return (r << 16) | (g << 8) | 0x44;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        int count = getFusionCount(stack);
        int capacity = getCapacity();
        tooltip.add(Component.translatable("item.xlvlib.fusion_vessel.count", count, capacity));
        tooltip.add(Component.literal(""));
        tooltip.add(Component.translatable("item.xlvlib.fusion_vessel.deposit").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.xlvlib.fusion_vessel.remove").withStyle(ChatFormatting.GRAY));
    }
}
