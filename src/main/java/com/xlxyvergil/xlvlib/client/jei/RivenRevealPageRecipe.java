package com.xlxyvergil.xlvlib.client.jei;

import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 裂罅揭示在 JEI 里的一条展示：一个未揭秘的裂罅 → 该页展示的若干裂罅类型。
 *
 * <p><b>为什么产物是一个列表：</b>揭示的产物类型来自 {@code RivenType} 的 8 个类型，
 * 旧版每个类型一页、共 8 页；输入对每个类型都完全相同，重复画 8 次输入毫无信息量。
 * 合成一页后输入只画一次，右侧网格一次列出全部类型。</p>
 *
 * <p><b>为什么仍然不画货币：</b>{@code RivenWorkbenchMenu#reveal} 不收费（只有 reroll 收），
 * 画上货币等于给出错误信息。</p>
 *
 * <p>栈的复制理由见 {@link ShopPageRecipe}：产物来自 {@code ItemVariantStacks#of}，
 * JEI 会长期缓存配方，不能与运行时物品共享引用。</p>
 *
 * @param input   输入：未揭秘的裂罅（数量 1）
 * @param outputs 产物：带 {@code xlcc_variant} 的裂罅栈（每个类型一个）
 */
public record RivenRevealPageRecipe(ItemStack input, List<ItemStack> outputs) {

    public RivenRevealPageRecipe {
        input = input == null ? ItemStack.EMPTY : input.copy();
        outputs = ShopPageRecipe.copyStacks(outputs);
    }
}
