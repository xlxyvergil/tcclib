package com.xlxyvergil.tcclib.variant;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 「变体定义 → 带 NBT 的物品栈」的唯一构造入口（契约见 SPLIT-PLAN §13.6 / §13.10）。
 *
 * <p>创造页和 JEI 都只认「NBT 读得回来」的 stack，所以本类承担 §13.10 第 1 条的责任：
 * 造出来的 stack 立刻用 {@link VariantNbt#read(ItemStack)} 回读校验，
 * 读不回来（写失败、档位越界等）、或变体 id 解析失败的，一律跳过并打 debug 日志，
 * <b>绝不把半成品 stack 交给创造页</b>。</p>
 *
 * <p>变体 id 一律写成带命名空间的全名（{@code definition.id().toString()}），
 * 避免裸路径在 {@link VariantDatapackSource#get(String)} 里撞上跨命名空间歧义。</p>
 */
public final class VariantStacks {

    private VariantStacks() {
    }

    /**
     * 造某个系列的全部变体 stack（一个变体定义 → 一个 stack，档位取定义自己的档位）。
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
     * @param variantId 变体 id（带命名空间或以裸路径唯一匹配）；解析失败返回 {@link ItemStack#EMPTY}
     * @param tier      写入 NBT 的档位；{@code null} 时用定义自己的档位
     * @return 带合法 NBT 的 stack，失败时 {@link ItemStack#EMPTY}
     */
    public static ItemStack of(@Nullable Item item, @Nullable String variantId,
                               @Nullable VariantDefinition.Tier tier) {
        if (item == null || variantId == null || variantId.isBlank()) {
            return ItemStack.EMPTY;
        }
        VariantDefinition definition = VariantDatapackSource.get(variantId);
        if (definition == null) {
            Tcclib.LOGGER.debug("变体 id '{}' 解析失败（数据包未装载该变体），跳过", variantId);
            return ItemStack.EMPTY;
        }
        ItemStack stack = create(item, definition, tier == null ? definition.tier() : tier);
        return stack == null ? ItemStack.EMPTY : stack;
    }

    // ------------------------------------------------------------------ 内部

    private static @Nullable ItemStack create(Item item, VariantDefinition definition) {
        return create(item, definition, definition.tier());
    }

    /**
     * 写 NBT 并回读校验。
     *
     * @return 校验通过的 stack；写失败返回 {@code null}（调用方跳过）
     */
    @Nullable
    private static ItemStack create(Item item, VariantDefinition definition, VariantDefinition.Tier tier) {
        ItemStack stack = new ItemStack(item);
        new VariantNbt(definition.id().toString(), definition.series(), tier).write(stack);
        if (VariantNbt.read(stack) == null) {
            Tcclib.LOGGER.debug("变体 {} 写入 NBT 后回读失败（物品 {}），已跳过", definition.id(), itemName(item));
            return null;
        }
        return stack;
    }

    private static String itemName(Item item) {
        return String.valueOf(ForgeRegistries.ITEMS.getKey(item));
    }
}
