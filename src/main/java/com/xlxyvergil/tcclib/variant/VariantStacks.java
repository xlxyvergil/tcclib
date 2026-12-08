package com.xlxyvergil.tcclib.variant;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 「变体定义 → 带 NBT 的物品栈」的唯一构造入口（契约见 SPLIT-PLAN §13.6 / §13.10）。
 *
 * <p>创造页和 JEI 都只认「NBT 读得回来」的 stack，所以本类承担 §13.10 第 1 条的责任：
 * 造出来的 stack 立刻用 {@link VariantNbt#read(ItemStack)} 回读校验，
 * 读不回来（写失败等）、或变体 id 解析失败的，一律跳过并打 debug 日志，
 * <b>绝不把半成品 stack 交给创造页</b>。</p>
 *
 * <p>变体 id 以 {@link ResourceLocation} 形式贯穿全链路（{@link VariantNbt} 的字段类型就是它），
 * 不存在「裸路径 / 全名」两种写法，也就没有跨命名空间歧义。</p>
 */
public final class VariantStacks {

    private VariantStacks() {
    }

    /**
     * 造某个系列的全部变体 stack（一个变体定义 → 一个 stack）。
     *
     * <p>顺序与 {@link VariantDatapackSource#bySeries(String)} 一致（按变体 id 排序），
     * 因此创造页顺序在多次数据包重载之间稳定。</p>
     *
     * @param item   系列对应的物品；{@code null} 返回空表
     * @param series 系列 key（变体 JSON 里的 {@code series} 原值）；空返回空表
     * @return 不可变列表；数据包尚未装载时为空表（不是 {@code null}）
     */
    public static List<ItemStack> build(@Nullable Item item, @Nullable String series) {
        if (item == null || series == null || series.isBlank()) {
            return List.of();
        }
        List<ItemStack> stacks = new ArrayList<>();
        for (VariantDefinition definition : VariantDatapackSource.bySeries(series)) {
            ItemStack stack = create(item, definition);
            if (stack != null) {
                stacks.add(stack);
            }
        }
        return List.copyOf(stacks);
    }

    /**
     * 造单个变体 stack。
     *
     * @param item      物品；{@code null} 返回 {@link ItemStack#EMPTY}
     * @param variantId 变体 id（必须带命名空间）；数据包未装载该变体时返回 {@link ItemStack#EMPTY}
     * @return 带合法 NBT 的 stack，失败时 {@link ItemStack#EMPTY}
     */
    public static ItemStack of(@Nullable Item item, @Nullable ResourceLocation variantId) {
        if (item == null || variantId == null) {
            return ItemStack.EMPTY;
        }
        VariantDefinition definition = VariantDatapackSource.get(variantId);
        if (definition == null) {
            Tcclib.LOGGER.debug("变体 id '{}' 解析失败（数据包未装载该变体），跳过", variantId);
            return ItemStack.EMPTY;
        }
        ItemStack stack = create(item, definition);
        return stack == null ? ItemStack.EMPTY : stack;
    }

    // ------------------------------------------------------------------ 内部

    /**
     * 写 NBT 并回读校验。
     *
     * @return 校验通过的 stack；写失败返回 {@code null}（调用方跳过）
     */
    @Nullable
    private static ItemStack create(Item item, VariantDefinition definition) {
        ItemStack stack = new ItemStack(item);
        new VariantNbt(definition.id(), definition.series()).write(stack);
        if (VariantNbt.read(stack) == null) {
            Tcclib.LOGGER.debug("变体 {} 写入 NBT 后回读失败（物品 {}），已跳过", definition.id(), itemName(item));
            return null;
        }
        CurioVariantItem.applyVariantRarity(stack);
        return stack;
    }

    private static String itemName(Item item) {
        return String.valueOf(BuiltInRegistries.ITEM.getKey(item));
    }
}
