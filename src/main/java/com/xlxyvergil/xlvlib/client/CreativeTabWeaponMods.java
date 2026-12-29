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
 * 跳过裂罅宿主后，枚举每个 {@link WeaponModItem} 的全部变体，按
 * {@link LibRarities#order(ResourceLocation)} 稀有度（common → uncommon → rare → epic → rift_legacy → rift → 未知）
 * 再按变体 id 字典序输出。
 */
public final class CreativeTabWeaponMods {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Set<String> WARNED_VARIANTS = ConcurrentHashMap.newKeySet();

    private CreativeTabWeaponMods() { }

    public record CardEntry(int rarityOrder, String variantId, ItemStack stack) { }

    /** 返回按固定稀有度规则排序的全部可变体武器改装卡（裂罅宿主不参与）。 */
    public static List<CardEntry> sortedCards(Item[] hosts) {
        List<CardEntry> entries = new ArrayList<>();
        if (hosts == null) return List.of();
        for (Item host : hosts) {
            if (!(host instanceof WeaponModItem weaponMod) || host instanceof RivenItem) {
                continue;
            }
            ResourceLocation hostKey = BuiltInRegistries.ITEM.getKey(host);
            if (hostKey == null) continue;
            for (String variantId : weaponMod.variantIds()) {
                ItemStack stack = ItemVariantStacks.of(host,
                        ResourceLocation.fromNamespaceAndPath(hostKey.getNamespace(), variantId));
                if (stack.isEmpty()) {
                    warnMissingVariant(hostKey.getNamespace() + ":" + variantId);
                    continue;
                }
                ItemVariantDefinition def = WeaponModItem.definitionOf(stack);
                if (def == null) {
                    warnMissingVariant(hostKey.getNamespace() + ":" + variantId);
                    continue;
                }
                entries.add(new CardEntry(LibRarities.order(def.rarityId()), variantId, stack));
            }
        }
        entries.sort(Comparator.comparingInt(CardEntry::rarityOrder).thenComparing(CardEntry::variantId));
        return List.copyOf(entries);
    }

    /** 将全部武器改装卡按固定稀有度顺序追加到创造页输出。 */
    public static void addSorted(CreativeModeTab.Output output, Item[] hosts) {
        for (CardEntry entry : sortedCards(hosts)) {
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
}
