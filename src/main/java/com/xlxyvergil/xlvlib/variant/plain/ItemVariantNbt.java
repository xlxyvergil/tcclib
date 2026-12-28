package com.xlxyvergil.xlvlib.variant.plain;

import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 新通用普通物品变体层的 NBT 助手（与旧 {@code VariantNbt} 独立，旧类不动）。
 *
 * <p>两个键平铺在根 tag 上，与旧层同名，因此新旧栈可互认：</p>
 * <pre>
 * xlcc_series  : String  系列 id（可选）
 * xlcc_variant : String  变体 id（完整 {@code <namespace>:<path>}）
 * </pre>
 *
 * <p>1.21.1：自定义 NBT 收在 {@code minecraft:custom_data} 组件里，一律经
 * {@link ItemNbtHelper} 读写，不直接碰组件。</p>
 */
public final class ItemVariantNbt {

    public static final String KEY_VARIANT = "xlcc_variant";
    public static final String KEY_SERIES = "xlcc_series";

    private ItemVariantNbt() {
    }

    /**
     * 读变体 id；无 NBT / 无键 / 非法 id / 空栈 → {@code null}，不抛异常。
     * 裸 path 由 {@link ResourceLocation#tryParse(String)} 解析为 {@code minecraft:<path>}
     * （查不到定义即无效，与旧行为一致）。
     */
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

    /** 读系列；无 NBT / 无键 / 空串 → {@code null}。 */
    @Nullable
    public static String readSeries(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !ItemNbtHelper.hasTag(stack)) {
            return null;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        if (!tag.contains(KEY_SERIES)) {
            return null;
        }
        String series = tag.getString(KEY_SERIES).trim();
        return series.isEmpty() ? null : series;
    }

    /**
     * 写入变体 id 与系列；{@code variantId == null} 时清掉两个键。
     * {@code series == null} 时只写变体键并移除系列键。
     */
    public static void write(@Nullable ItemStack stack, @Nullable ResourceLocation variantId, @Nullable String series) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        if (variantId == null) {
            clear(stack);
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
    public static void clear(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        ItemNbtHelper.updateTag(stack, tag -> {
            tag.remove(KEY_SERIES);
            tag.remove(KEY_VARIANT);
        });
    }
}
