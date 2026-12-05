package com.xlxyvergil.tcclib.util;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.function.Consumer;

/**
 * 物品自定义 NBT 的统一读写入口（1.21.1 版：自定义 NBT 收在 {@code minecraft:custom_data} 组件里）。
 *
 * <p>1.20.1 的 {@code ItemStack#getTag()/setTag()/hasTag()} 在 1.21 已被整块移除，
 * 自定义数据只能放在 {@link DataComponents#CUSTOM_DATA} 组件里。三仓共 65 处调用点都走本类，
 * 因此这里换实现、不动调用方签名——这是整条 1.21.1 迁移里唯一需要理解组件系统的咽喉点。</p>
 *
 * <p>组件语义与旧 tag 有三点差异，本类负责把它们抹平：</p>
 * <ol>
 *   <li>组件不存在等价于「旧 tag 为 null」。{@link #getTag(ItemStack)} 一律返回<b>可变副本</b>，
 *       调用方可以放心就地改，改完自己 {@link #setTag} 或直接走 {@link #updateTag}。</li>
 *   <li>空 CompoundTag 不再写进组件：{@code CustomData.of(new CompoundTag())} 本身合法，
 *       但会让「无自定义数据」的物品凭空多一个组件，nbt 比对、配方匹配、JEI 显示都会变样。
 *       所以 {@link #setTag} 在 tag 为空时直接移除组件。</li>
 *   <li>{@link CustomData#copyTag()} 返回可变副本（不共享存储），可以直接交给调用方。</li>
 * </ol>
 */
public final class ItemNbtHelper {

    private ItemNbtHelper() {
    }

    /** 读取自定义 NBT 的副本；标签不存在时返回空 CompoundTag（永不返回 null）。 */
    public static CompoundTag getTag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag();
    }

    /** 是否存有自定义 NBT。空标签视同没有。 */
    public static boolean hasTag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && !data.isEmpty();
    }

    /** 覆写自定义 NBT；tag 为空时移除该组件（不残留空组件）。 */
    public static void setTag(ItemStack stack, CompoundTag tag) {
        if (tag == null || tag.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
            return;
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** 就地修改自定义 NBT。 */
    public static void updateTag(ItemStack stack, Consumer<CompoundTag> updater) {
        CompoundTag tag = getTag(stack);
        updater.accept(tag);
        setTag(stack, tag);
    }
}
