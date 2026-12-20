package com.xlxyvergil.tcclib.client.jei;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 泰辛商店「购买」页在 JEI 里的一条展示：一页网格里的若干商品，各自带单价与货币。
 *
 * <p><b>为什么价格不进槽位：</b>旧版用「货币 × 数量 → 商品」的箭头把单价画在货币槽上，
 * 一页只能表达一笔交易。网格里没有逐槽的货币槽可放，也不该给每个商品配一个货币图标
 * （那会把 8 倍槽位浪费在同一个物品上），所以单价改走槽位 tooltip：
 * 一个商品槽 = 一个商品，悬停就能看到它自己要多少货币。</p>
 *
 * <p><b>货币逐条给：</b>商品表来自数据包，每条商品可以指定自己的货币物品，
 * 所以这里存的是一个与 {@link #results} 平行的货币栈列表，而不是整页共用一个。
 * JEI 只把它用于 tooltip 的货币名，不占槽位。</p>
 *
 * <p><b>为什么三个列表按较短的一方截断：</b>列表由生成端平行构造，理论上等长；若将来某一侧
 * 漏填，抛异常会让整页 JEI 崩掉，而截断只会少画一个槽。
 * 少一个槽远好于整页消失。</p>
 *
 * <p>栈的复制理由见 {@link ShopPageRecipe}。</p>
 *
 * @param results    本页的商品栈（顺序即槽位顺序）
 * @param costs      与 {@link #results} 一一对应的单价（多少个货币物品）
 * @param currencies 与 {@link #results} 一一对应的货币物品（仅用于 tooltip 显示货币名，不占槽位）
 */
public record ShopPurchasePageRecipe(List<ItemStack> results, List<Integer> costs, List<ItemStack> currencies) {

    public ShopPurchasePageRecipe {
        results = ShopPageRecipe.copyStacks(results);
        costs = copyCosts(costs);
        currencies = ShopPageRecipe.copyStacks(currencies);
        // 长度不一致时按较短的一方截断；subList + copyOf 拿到的是一份独立副本，不是视图。
        int size = Math.min(Math.min(results.size(), costs.size()), currencies.size());
        results = List.copyOf(results.subList(0, size));
        costs = List.copyOf(costs.subList(0, size));
        currencies = List.copyOf(currencies.subList(0, size));
    }

    /** 复制单价列表：{@code null} 视为 0，同样是为了不触发 {@code List.copyOf} 的 NPE。 */
    private static List<Integer> copyCosts(List<Integer> source) {
        if (source == null || source.isEmpty()) {
            return List.of();
        }
        List<Integer> copy = new ArrayList<>(source.size());
        for (Integer cost : source) {
            copy.add(cost == null ? 0 : cost);
        }
        return List.copyOf(copy);
    }
}
