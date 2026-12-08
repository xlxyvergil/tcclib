package com.xlxyvergil.tcclib.variant;

import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * 变体 NBT 的唯一读写入口（契约见 SPLIT-PLAN §13.3）。
 *
 * <p>两个键平铺在根 tag 上，<b>不嵌套</b>：</p>
 * <pre>
 * tcc_series  : String  系列 id（可选）
 * tcc_variant : String  件 id（必填，决定译名/模型/槽位/属性/进化目标）
 * </pre>
 *
 * <p><b>null 安全语义：</b>{@link #read(ItemStack)} 对「没有 NBT / 没有 {@code tcc_variant} /
 * 件 id 不是合法的 {@code <namespace>:<path>}」一律返回 {@code null}，调用方按 null 降级
 * （物品层据此走「紫黑缺贴图」分支，创造页据此跳过该 stack，见 §13.10）。</p>
 *
 * <p>NBT 一律经 {@link ItemNbtHelper} 读写，不直接碰 {@code ItemStack#getTag()}。</p>
 *
 * @param variantId 件 id（**必须带命名空间**；解析在 {@link #read(CompoundTag)} 边界完成，
 *                  非法 id 在类型层面不可表示）
 * @param series    系列 id；未写入时为 {@code null}
 */
public record VariantNbt(ResourceLocation variantId, @Nullable String series) {

    public static final String KEY_SERIES = "tcc_series";
    public static final String KEY_VARIANT = "tcc_variant";

    public VariantNbt {
        Objects.requireNonNull(variantId, "variantId");
    }

    // ------------------------------------------------------------------ 读

    /**
     * 从物品读变体；任何不合法的情况返回 {@code null}，不抛异常。
     *
     * @param stack 目标物品；{@code null} 视作没有数据
     */
    @Nullable
    public static VariantNbt read(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !ItemNbtHelper.hasTag(stack)) {
            return null;
        }
        return read(ItemNbtHelper.getTag(stack));
    }

    /**
     * 从根 tag 读变体（{@link #read(ItemStack)} 的底层形态，供已经拿到 tag 的调用方使用）。
     *
     * <p>{@code tcc_variant} 必须是合法的 {@code <namespace>:<path>}；解析失败返回 {@code null}，
     * 调用方按「无变体」降级。<b>裸 path 不支持</b>（{@code tryParse} 不会把它补成
     * {@code minecraft:} 再放过——解析失败就是失败）。</p>
     *
     * @param tag 根 tag；{@code null} 返回 {@code null}
     */
    @Nullable
    public static VariantNbt read(@Nullable CompoundTag tag) {
        if (tag == null || !tag.contains(KEY_VARIANT)) {
            return null;
        }
        // 解析收口在 NBT 边界：裸 path 与非法字符都在这里被拒，
        // 之后整条链路只持有 ResourceLocation，不需要再判断「带没带命名空间」
        ResourceLocation variantId = ResourceLocation.tryParse(tag.getString(KEY_VARIANT).trim());
        if (variantId == null) {
            return null;
        }
        // 缺 tcc_series 是合法数据（系列只是排版本信息）
        String series = tag.contains(KEY_SERIES) ? tag.getString(KEY_SERIES).trim() : null;
        if (series != null && series.isEmpty()) {
            series = null;
        }
        return new VariantNbt(variantId, series);
    }

    // ------------------------------------------------------------------ 写

    /** 把本数据写回物品（覆写两个键；{@code series} 为空时移除对应键）。 */
    public void write(ItemStack stack) {
        Objects.requireNonNull(stack, "stack");
        ItemNbtHelper.updateTag(stack, tag -> {
            tag.putString(KEY_VARIANT, this.variantId.toString());
            if (this.series != null) {
                tag.putString(KEY_SERIES, this.series);
            } else {
                tag.remove(KEY_SERIES);
            }
        });
    }

    /** 清掉两个变体键（其余 NBT 原样保留）。 */
    public static void clear(ItemStack stack) {
        Objects.requireNonNull(stack, "stack");
        ItemNbtHelper.updateTag(stack, tag -> {
            tag.remove(KEY_SERIES);
            tag.remove(KEY_VARIANT);
        });
    }
}
