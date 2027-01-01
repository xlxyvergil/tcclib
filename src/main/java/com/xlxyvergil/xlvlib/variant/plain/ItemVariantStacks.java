package com.xlxyvergil.xlvlib.variant.plain;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModHosts;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import com.xlxyvergil.xlvlib.registry.LibRarities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 新通用层「变体定义 → 带 NBT 的物品栈」的构造入口。
 *
 * <p>写出的 NBT 与旧栈同键（{@code xlcc_variant} = 完整 id、{@code xlcc_series} = series），
 * 因此旧战利品表与读取工具都能识别新栈。造出的 stack 立刻用
 * {@link ItemVariantNbt#readVariantId(ItemStack)} 回读校验，失败则跳过。</p>
 */
public final class ItemVariantStacks {

    private ItemVariantStacks() {
    }

    /**
     * 造某个系列的全部变体 stack（顺序与 {@link ItemVariantDatapackSource#bySeries(String)} 一致）。
     * series 是跨命名空间的逻辑分组，这里只保留「变体定义命名空间 == 物品注册命名空间」的条目，
     * 避免把其他模组同系列的变体 id 挂到本物品上生成无法安装的非法栈。
     *
     * @param item   系列对应的物品；{@code null} 返回空表
     * @param series 系列 key；空返回空表
     * @return 不可变列表；未加载时为空表（非 {@code null}）
     */
    public static List<ItemStack> build(@Nullable Item item, @Nullable String series) {
        if (item == null || series == null || series.isBlank()) {
            return List.of();
        }
        List<ItemStack> stacks = new ArrayList<>();
        if (item instanceof WeaponModItem) {
            for (ItemVariantDefinition definition : WeaponModDefinitions.source().series(series)) {
                ItemStack stack = of(item, definition.id());
                if (!stack.isEmpty()) stacks.add(stack);
            }
            return List.copyOf(stacks);
        }
        for (ItemVariantDefinition definition : ItemVariantDatapackSource.bySeries(series)) {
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
     * @param variantId 变体 id；定义不存在返回 {@link ItemStack#EMPTY}
     */
    public static ItemStack of(@Nullable Item item, @Nullable ResourceLocation variantId) {
        if (item == null || variantId == null) {
            return ItemStack.EMPTY;
        }
        // Shop, silver and recipe outputs must carry the local conflict group, not display series.
        if (item instanceof WeaponModItem) {
            ItemStack result = WeaponModHosts.create(variantId);
            return !result.isEmpty() && result.getItem() == item ? result : ItemStack.EMPTY;
        }
        ItemVariantDefinition definition = ItemVariantDatapackSource.get(variantId);
        if (definition == null) {
            Xlvlib.LOGGER.debug("通用物品变体 id '{}' 解析失败（数据包未装载该变体），跳过", variantId);
            return ItemStack.EMPTY;
        }
        ItemStack stack = create(item, definition);
        return stack == null ? ItemStack.EMPTY : stack;
    }

    // ------------------------------------------------------------------ 内部

    /** 写 NBT 并回读校验；失败返回 {@code null}。 */
    @Nullable
    private static ItemStack create(Item item, ItemVariantDefinition definition) {
        ResourceLocation itemKey = BuiltInRegistries.ITEM.getKey(item);
        if (itemKey == null || !itemKey.getNamespace().equals(definition.id().getNamespace())) {
            // 变体定义的命名空间必须与宿主物品一致（与 WeaponModItem.profileOf 的校验同一口径）
            return null;
        }
        ItemStack stack = new ItemStack(item);
        ItemVariantNbt.write(stack, definition.id(), definition.series());
        // 1.21.1：Item 不再有 getRarity(ItemStack) 可覆写，变体稀有度写进 DataComponents.RARITY
        // 与通用变体口径一致：无效/未登记的稀有度固定为 COMMON。
        Rarity declared = LibRarities.get(definition.rarityId());
        stack.set(DataComponents.RARITY, declared == null ? Rarity.COMMON : declared);
        if (!Objects.equals(ItemVariantNbt.readVariantId(stack), definition.id())) {
            Xlvlib.LOGGER.debug("通用物品变体 {} 写入 NBT 后回读失败（物品 {}），已跳过",
                    definition.id(), itemName(item));
            return null;
        }
        return stack;
    }

    private static String itemName(Item item) {
        return String.valueOf(BuiltInRegistries.ITEM.getKey(item));
    }
}
