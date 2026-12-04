package com.xlxyvergil.tcclib.api.items;

import javax.annotation.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * 可绑定标记接口：物品实现它即表示支持「绑定到某个实体」的语义。
 * <p>判定与实现在各内容模组侧，本库只提供标记与两个<b>带默认实现</b>的查询方法，
 * 供跨模组的 instanceof 判定复用（本库的 tooltip 基座靠它替代对具体绑定物品类的 instanceof）。</p>
 */
public interface IBindable {

    /**
     * 该实例当前是否处于「已绑定」状态（例如需要绑定结晶才可使用）。
     * <p>默认 {@code false}，老实现只写了标记、不关心 tooltip 时不必改动。</p>
     */
    default boolean isBound(ItemStack stack) {
        return false;
    }

    /**
     * 已绑定时要追加到 tooltip 的提示行；返回 {@code null} 表示不显示。
     * <p>默认 {@code null}。内容模组返回自己的语言键组件即可，样式由调用方套。</p>
     */
    @Nullable
    default Component getBindHint(ItemStack stack) {
        return null;
    }
}
