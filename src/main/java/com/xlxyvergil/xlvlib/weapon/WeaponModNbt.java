package com.xlxyvergil.xlvlib.weapon;

import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * XLCC 自有的改装件变体 NBT 键读写（不引用 xlvlib 旧版改装件变体层的 NBT 类）。
 *
 * <p>两个键平铺在物品根 tag 上：{@code xlcc_variant}（完整变体 id）与 {@code xlcc_series}（系列，可选）。
 * 与 xlvlib 新通用层 {@code ItemVariantNbt} 写出的键完全相同，栈可互认。</p>
 */
public final class WeaponModNbt {

    public static final String KEY_VARIANT = "xlcc_variant";
    public static final String KEY_SERIES = "xlcc_series";

    private WeaponModNbt() {
    }

    /** 读变体 id；无 NBT / 无键 / 非法 id → {@code null}。 */
    @Nullable
    public static ResourceLocation readVariantId(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !ItemNbtHelper.hasTag(stack)) {
            return null;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        if (!tag.contains(KEY_VARIANT)) {
            return null;
        }
        return ResourceLocation.tryParse(tag.getString(KEY_VARIANT).trim());
    }

    /** 写入变体 id 与系列（{@code series == null} 时移除系列键）；只改这两个键。 */
    public static void writeVariant(@Nullable ItemStack stack, ResourceLocation variantId, @Nullable String series) {
        if (stack == null || stack.isEmpty() || variantId == null) {
            return;
        }
        ItemNbtHelper.updateTag(stack, tag -> {
            tag.putString(KEY_VARIANT, variantId.toString());
            if (series != null) {
                tag.putString(KEY_SERIES, series);
            } else {
                tag.remove(KEY_SERIES);
            }
        });
    }

    /** 清掉两个变体键（其余 NBT 原样保留）。 */
    public static void clearVariant(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        ItemNbtHelper.updateTag(stack, tag -> {
            tag.remove(KEY_SERIES);
            tag.remove(KEY_VARIANT);
        });
    }
}
