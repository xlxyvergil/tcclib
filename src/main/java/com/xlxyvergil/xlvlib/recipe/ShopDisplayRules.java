package com.xlxyvergil.xlvlib.recipe;

import com.xlxyvergil.xlvlib.registry.LibRarities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Comparator;

/**
 * 商店统一样式与排序规则：所有模组的商店界面只声明商品与稀有度，
 * 排序与名称颜色均由此类决定，避免每个模组各写一份比较器与颜色表。
 *
 * <p>排序：稀有度固定顺序（common → uncommon → rare → epic → rift_legacy → rift → 未知）
 * → 价格升序 → 物品注册名 path 字典序 → 条目 id 兜底。</p>
 */
public final class ShopDisplayRules {

    private ShopDisplayRules() {
    }

    /** 通用排序比较函数。 */
    public static int compare(ItemStack a, int priceA, @Nullable ResourceLocation idA,
                              ItemStack b, int priceB, @Nullable ResourceLocation idB) {
        int byRarity = Integer.compare(LibRarities.orderOf(a), LibRarities.orderOf(b));
        if (byRarity != 0) {
            return byRarity;
        }
        int byPrice = Integer.compare(priceA, priceB);
        if (byPrice != 0) {
            return byPrice;
        }
        int byItem = itemPath(a).compareTo(itemPath(b));
        if (byItem != 0) {
            return byItem;
        }
        return String.valueOf(idA).compareTo(String.valueOf(idB));
    }

    /** 适用于 Lib 商店条目配方的统一比较器。 */
    public static Comparator<ShopEntryRecipe> entries() {
        return (a, b) -> compare(a.stack(), a.price(), a.getId(), b.stack(), b.price(), b.getId());
    }

    private static String itemPath(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key == null ? "" : key.getPath();
    }

    /** 商品名称颜色：与 tooltip 的稀有度颜色完全一致（由 LibRarities.color 统一决定）。 */
    public static int nameColor(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0xFFFFFFFF;
        }
        return nameColor(LibRarities.rarityIdOf(stack));
    }

    /** 按稀有度 id 取商品名称颜色，等同于 tooltip 的稀有度色。 */
    public static int nameColor(@Nullable ResourceLocation rarityId) {
        return rgb(LibRarities.color(rarityId));
    }

    private static int rgb(ChatFormatting formatting) {
        Integer color = formatting.getColor();
        return color == null ? 0xFFFFFF : color;
    }
}
