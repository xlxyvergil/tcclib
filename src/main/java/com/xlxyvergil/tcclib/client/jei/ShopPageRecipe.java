package com.xlxyvergil.tcclib.client.jei;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 泰辛工作台「出售 / 强化」页在 JEI 里的一条展示：一页网格装多个物品。
 *
 * <p><b>为什么从「一条记录一个物品」改成一条记录一页：</b>旧版每个物品占一页，
 * 可出售 / 可强化各有八十多页，玩家要翻八十多次才看得完；改成网格后一页能放下一整批，
 * 翻页次数从「物品数」降到「页数」。</p>
 *
 * <p><b>为什么在这里复制栈：</b>JEI 会把配方长期缓存，而列表里的栈来自
 * {@code ItemVariantStacks#build} 的返回值，调用方可能继续改动它们；不复制的话，
 * 任何一处 {@code setCount} 都会串改另一页的展示。{@code List.copyOf} 额外保证
 * 列表不可变，防止后续代码往里塞东西。</p>
 *
 * <p>空列表是合法输入（变体定义还没同步到客户端时会这样），此时本记录表示「一页零个槽」，
 * 生成端不会产出这种配方，但类别必须能安全地画出空页而不是 NPE。</p>
 *
 * @param items 本页要展示的物品栈（顺序即槽位顺序，长度由生成端按每页上限切好）
 */
public record ShopPageRecipe(List<ItemStack> items) {

    public ShopPageRecipe {
        items = copyStacks(items);
    }

    /**
     * 复制一组物品栈：逐栈 {@link ItemStack#copy()}，并把 {@code null} 退化成空栈。
     *
     * <p>{@code null} 必须处理：{@code List.copyOf} 遇到 null 元素会直接抛 NPE，
     * 而 JEI 对空栈只是跳过该槽，所以空栈是更安全的降级。</p>
     *
     * <p>包内共用：{@link ShopPurchasePageRecipe} 与 {@link RivenRevealPageRecipe} 的
     * 列表字段走同一套复制逻辑，避免三处各写一遍再走样。</p>
     */
    static List<ItemStack> copyStacks(List<ItemStack> source) {
        if (source == null || source.isEmpty()) {
            return List.of();
        }
        List<ItemStack> copy = new ArrayList<>(source.size());
        for (ItemStack stack : source) {
            copy.add(stack == null ? ItemStack.EMPTY : stack.copy());
        }
        return List.copyOf(copy);
    }
}
