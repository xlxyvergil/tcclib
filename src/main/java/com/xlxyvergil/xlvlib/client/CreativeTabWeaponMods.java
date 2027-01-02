package com.xlxyvergil.xlvlib.client;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.xlvlib.registry.LibRarities;
import com.xlxyvergil.xlvlib.riven.RivenItem;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantNbt;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantStacks;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 创造模式标签页的武器改装卡固定排序规则（全库共用）：
 * 创造页条目的统一固定排序规则（卡牌与普通道具一致）：
 * 宿主物品注册顺序（数字注册 ID）→ 稀有度 {@link LibRarities#order(ResourceLocation)}
 * （common → uncommon → rare → epic → rift_legacy → rift → 未知）→ 限定分组（{@code weapon_types}
 * 规范化后相同者相邻）→ 变体 id 字典序 → NBT 字符串字典序。
 * 全部规则由 Lib 决定，内容模组不传排序参数。
 */
public final class CreativeTabWeaponMods {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Set<String> WARNED_VARIANTS = ConcurrentHashMap.newKeySet();

    private CreativeTabWeaponMods() { }

    public record CardEntry(int rarityOrder, String variantId, ItemStack stack) { }

    /**
     * 收集指定路径前缀与宿主范围内的全部改装卡栈（不排序；顺序统一由 {@link LibCreativeTabs} 接管）。
     * 内容模组只声明要展示什么，排序规则完全由 Lib 决定。
     */
    public static List<ItemStack> cardStacks(@javax.annotation.Nullable String pathPrefix, Item[] hosts) {
        List<ItemStack> stacks = new ArrayList<>();
        if (hosts == null) {
            return List.of();
        }
        List<Item> hostList = java.util.Arrays.asList(hosts);
        for (ItemVariantDefinition def : com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source().variants().values()) {
            if (pathPrefix != null && !def.id().getPath().startsWith(pathPrefix)) {
                continue;
            }
            ItemStack stack = com.xlxyvergil.xlvlib.weapon.api.WeaponModHosts.create(def.id());
            if (stack.isEmpty() || !hostList.contains(stack.getItem())) {
                continue;
            }
            stacks.add(stack);
        }
        return stacks;
    }

    /** 返回按固定稀有度规则排序的全部可变体武器改装卡（裂罅宿主不参与）。 */
    public static List<CardEntry> sortedCards(Item[] hosts) {
        return sortedCards(null, hosts);
    }

    /** 仅包含定义路径以指定前缀开头的卡牌（如 {@code mycards/}）；null 表示不筛选。 */
    public static List<CardEntry> sortedCards(@javax.annotation.Nullable String pathPrefix, Item[] hosts) {
        List<CardEntry> entries = new ArrayList<>();
        Map<String, String> restrictionKeys = new HashMap<>();
        if (hosts == null) return List.of();
        for (ItemVariantDefinition def : com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source().variants().values()) {
            if (pathPrefix != null && !def.id().getPath().startsWith(pathPrefix)) continue;
            ItemStack stack = com.xlxyvergil.xlvlib.weapon.api.WeaponModHosts.create(def.id());
            if (stack.isEmpty() || !java.util.Arrays.asList(hosts).contains(stack.getItem())) continue;
            String variantId = def.id().toString();
            entries.add(new CardEntry(LibRarities.order(def.rarityId()), variantId, stack));
            restrictionKeys.put(variantId, restrictionKey(
                    com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source().rawJson(def.id())));
        }
        entries.sort(entryOrder(restrictionKeys));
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
        List<CardEntry> entries = new ArrayList<>();
        Map<String, String> restrictionKeys = new HashMap<>();
        if (source == null || factory == null) return List.of();
        for (ItemVariantDefinition def : source.variants().values()) {
            if (filter != null && !filter.test(def)) continue;
            ItemStack stack = factory.apply(def.id());
            if (stack == null || stack.isEmpty()) continue;
            String variantId = def.id().toString();
            entries.add(new CardEntry(LibRarities.order(def.rarityId()), variantId, stack));
            restrictionKeys.put(variantId, restrictionKey(source.rawJson(def.id())));
        }
        entries.sort(entryOrder(restrictionKeys));
        return List.copyOf(entries);
    }

    /**
     * 按统一固定规则排序任意创造页条目（变体卡牌与普通道具可一起传入）。
     * 同一物品注册 id 内再按稀有度、限定、变体 id、NBT 排序。
     */
    public static List<ItemStack> sortedStacks(java.util.Collection<ItemStack> stacks) {
        List<ItemStack> list = new ArrayList<>();
        if (stacks == null) {
            return List.of();
        }
        for (ItemStack stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                list.add(stack);
            }
        }
        list.sort(Comparator
                .comparingInt(CreativeTabWeaponMods::hostRegistrationOrder)
                .thenComparingInt(LibRarities::orderOf)
                .thenComparing(CreativeTabWeaponMods::stackRestrictionKey)
                .thenComparing(CreativeTabWeaponMods::stackVariantId)
                .thenComparing(CreativeTabWeaponMods::stackNbtKey));
        return List.copyOf(list);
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

    private static Comparator<CardEntry> entryOrder(Map<String, String> restrictionKeys) {
        return Comparator
                .comparingInt((CardEntry entry) -> hostRegistrationOrder(entry.stack()))
                .thenComparingInt(CardEntry::rarityOrder)
                .thenComparing(entry -> restrictionKeys.getOrDefault(entry.variantId(), ""))
                .thenComparing(CardEntry::variantId);
    }

    private static int hostRegistrationOrder(ItemStack stack) {
        int id = BuiltInRegistries.ITEM.getId(stack.getItem());
        return id < 0 ? Integer.MAX_VALUE : id;
    }

    private static String stackVariantId(ItemStack stack) {
        ResourceLocation id = ItemVariantNbt.readVariantId(stack);
        return id == null ? "" : id.toString();
    }

    private static String stackRestrictionKey(ItemStack stack) {
        ResourceLocation id = ItemVariantNbt.readVariantId(stack);
        if (id == null) {
            return "";
        }
        return restrictionKey(com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source().rawJson(id));
    }

    private static String stackNbtKey(ItemStack stack) {
        net.minecraft.nbt.CompoundTag tag = ItemNbtHelper.getTag(stack);
        return tag == null ? "" : tag.toString();
    }

    /**
     * 限定分组键：把 {@code weapon_types} 的 kinds 与 fire_modes 规范化（排序后拼接）。
     * 未设限返回空串（排在最前），无法解析返回兜底键（排最后），相同限定必然相邻。
     */
    private static String restrictionKey(@javax.annotation.Nullable com.google.gson.JsonObject raw) {
        var spec = com.xlxyvergil.xlvlib.weapon.WeaponTypeRestriction.parse(raw);
        if (spec == null) {
            return "~invalid";
        }
        if (spec.unrestricted()) {
            return "";
        }
        StringBuilder key = new StringBuilder();
        spec.weaponKinds().stream()
                .filter(java.util.Objects::nonNull)
                .map(ResourceLocation::toString)
                .sorted()
                .forEach(kind -> key.append(kind).append(','));
        if (!spec.fireModes().isEmpty()) {
            key.append('|');
            spec.fireModes().stream().sorted().forEach(mode -> key.append(mode).append(','));
        }
        return key.toString();
    }
}
