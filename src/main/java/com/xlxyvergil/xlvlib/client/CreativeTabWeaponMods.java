package com.xlxyvergil.xlvlib.client;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.xlvlib.registry.LibRarities;
import com.xlxyvergil.xlvlib.riven.RivenItem;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 创造模式标签页的武器改装卡固定排序规则（全库共用）：
 * 跳过裂罅宿主后，枚举每个 {@link WeaponModItem} 的全部变体：
 * 先按宿主物品顺序（调用方给出的 hostOrder 注册/槽位顺序）分组，
 * 同一宿主内再按 {@link LibRarities#order(ResourceLocation)} 稀有度
 * （common → uncommon → rare → epic → rift_legacy → rift → 未知）与变体 id 字典序输出。
 */
public final class CreativeTabWeaponMods {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Set<String> WARNED_VARIANTS = ConcurrentHashMap.newKeySet();

    private CreativeTabWeaponMods() { }

    public record CardEntry(int rarityOrder, String variantId, ItemStack stack) { }

    /** 返回按固定稀有度规则排序的全部可变体武器改装卡（裂罅宿主不参与）。 */
    public static List<CardEntry> sortedCards(Item[] hosts) {
        return sortedCards(null, hosts);
    }

    /** 仅包含定义路径以指定前缀开头的卡牌（如 {@code xlcc/}）；null 表示不筛选。 */
    public static List<CardEntry> sortedCards(@javax.annotation.Nullable String pathPrefix, Item[] hosts) {
        List<CardEntry> entries = new ArrayList<>();
        if (hosts == null) return List.of();
        for (ItemVariantDefinition def : com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source().variants().values()) {
            if (pathPrefix != null && !def.id().getPath().startsWith(pathPrefix)) continue;
            ItemStack stack = com.xlxyvergil.xlvlib.weapon.api.WeaponModHosts.create(def.id());
            if (stack.isEmpty() || !java.util.Arrays.asList(hosts).contains(stack.getItem())) continue;
            entries.add(new CardEntry(LibRarities.order(def.rarityId()), def.id().toString(), stack));
        }
        entries.sort(entryOrder(hosts));
        return List.copyOf(entries);
    }

    /**
     * 按同一固定稀有度规则排序任意内容模组声明的变体源；筛选与建栈方式由调用方提供。
     * 内容模组只需声明变体数据（含 rarity）与宿主建栈方式，不自行编写排序。
     */
    public static List<CardEntry> sortedVariants(
            com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource source,
            @javax.annotation.Nullable java.util.function.Predicate<ItemVariantDefinition> filter,
            java.util.function.Function<ResourceLocation, ItemStack> factory) {
        return sortedVariants(source, filter, factory, null);
    }

    /**
     * 同 {@link #sortedVariants(ItemVariantDatapackSource, java.util.function.Predicate, java.util.function.Function)}，
     * 但按 {@code hostOrder} 给出的宿主物品顺序分组，组内再按稀有度与变体 id 排序；
     * {@code hostOrder} 为 {@code null} 时退回全局稀有度排序。
     */
    public static List<CardEntry> sortedVariants(
            com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource source,
            @javax.annotation.Nullable java.util.function.Predicate<ItemVariantDefinition> filter,
            java.util.function.Function<ResourceLocation, ItemStack> factory,
            @javax.annotation.Nullable Item[] hostOrder) {
        List<CardEntry> entries = new ArrayList<>();
        if (source == null || factory == null) return List.of();
        for (ItemVariantDefinition def : source.variants().values()) {
            if (filter != null && !filter.test(def)) continue;
            ItemStack stack = factory.apply(def.id());
            if (stack == null || stack.isEmpty()) continue;
            entries.add(new CardEntry(LibRarities.order(def.rarityId()), def.id().toString(), stack));
        }
        entries.sort(entryOrder(hostOrder));
        return List.copyOf(entries);
    }

    /** 将全部武器改装卡按固定稀有度顺序追加到创造页输出。 */
    public static void addSorted(CreativeModeTab.Output output, Item[] hosts) {
        addSorted(output, null, hosts);
    }

    /** 追加定义路径以指定前缀开头的卡牌；null 表示不筛选。 */
    public static void addSorted(CreativeModeTab.Output output, @javax.annotation.Nullable String pathPrefix, Item[] hosts) {
        for (CardEntry entry : sortedCards(pathPrefix, hosts)) {
            ItemStack stack = entry.stack();
            if (stack.getCount() != 1) {
                stack.setCount(1);
            }
            output.accept(stack);
        }
    }

    private static void warnMissingVariant(String variantId) {
        if (WARNED_VARIANTS.add(variantId)) {
            LOGGER.warn("创造页跳过变体 {}：本地变体定义里找不到它（检查 weapon_mods 数据是否已加载）", variantId);
        }
    }

    private static Comparator<CardEntry> entryOrder(@javax.annotation.Nullable Item[] hostOrder) {
        if (hostOrder == null) {
            return Comparator.comparingInt(CardEntry::rarityOrder).thenComparing(CardEntry::variantId);
        }
        return Comparator
                .comparingInt((CardEntry entry) -> hostIndex(entry.stack(), hostOrder))
                .thenComparing(entry -> hostKey(entry.stack()))
                .thenComparingInt(CardEntry::rarityOrder)
                .thenComparing(CardEntry::variantId);
    }

    private static int hostIndex(ItemStack stack, Item[] hostOrder) {
        for (int i = 0; i < hostOrder.length; i++) {
            if (hostOrder[i] != null && hostOrder[i] == stack.getItem()) {
                return i;
            }
        }
        return Integer.MAX_VALUE;
    }

    private static String hostKey(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null ? "" : id.toString();
    }
}
