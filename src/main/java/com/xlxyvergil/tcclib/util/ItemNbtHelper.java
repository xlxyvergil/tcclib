package com.xlxyvergil.tcclib.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

/**
 * 物品自定义 NBT 的统一读写入口（1.20.1 直接读写 ItemStack tag）。
 */
public final class ItemNbtHelper {

    private ItemNbtHelper() {
    }

    /** 读取自定义 NBT 的副本；标签不存在时返回空 CompoundTag（永不返回 null）。 */
    public static CompoundTag getTag(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? new CompoundTag() : tag.copy();
    }

    /** 是否存有自定义 NBT。 */
    public static boolean hasTag(ItemStack stack) {
        return stack.hasTag() && !stack.getTag().isEmpty();
    }

    /** 覆写自定义 NBT；tag 为空时移除该标签。 */
    public static void setTag(ItemStack stack, CompoundTag tag) {
        stack.setTag(tag.isEmpty() ? null : tag);
    }

    /** 就地修改自定义 NBT。 */
    public static void updateTag(ItemStack stack, Consumer<CompoundTag> updater) {
        CompoundTag tag = getTag(stack);
        updater.accept(tag);
        setTag(stack, tag);
    }
}
