package com.xlxyvergil.tcclib.variant;

import com.xlxyvergil.tcclib.util.TabFillingRegistry;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceKey;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

/**
 * 把 {@link VariantStacks#build} 包装成 {@link TabFillingRegistry} 能吃的形状
 * （契约见 SPLIT-PLAN §13.6：创造页只列「NBT 合法」的变体 stack）。
 *
 * <p><b>本类不写死任何 tab key，也不认识任何具体物品</b>，内容模组一行接入：</p>
 * <pre>
 * VariantTabExpander.register(CreativeModeTabs.TOOLS_AND_UTILITIES, MyItems.SERIES_ITEM, "zhuhuo");
 * </pre>
 *
 * <p>注册的是 {@link Supplier}，每次 tab 重建都会重新求值，因此数据包重载后
 * 新增/删除的变体会自动生效，无需重启游戏。</p>
 */
public final class VariantTabExpander {

    private VariantTabExpander() {
    }

    /**
     * 把一个系列的变体登记进指定创造页。
     *
     * <p>参数非法（{@code null}/空系列）时静默忽略并 debug 日志：创造页内容不是关键路径，
     * 不该让配置写错的内容模组直接崩在 {@code BuildCreativeModeTabContentsEvent} 里。</p>
     *
     * @param tab    目标创造页 key
     * @param item   该系列对应的物品
     * @param series 变体 JSON 里的 {@code series} 原值
     */
    public static void register(@Nullable ResourceKey<CreativeModeTab> tab, @Nullable Item item,
                                @Nullable String series) {
        if (tab == null || item == null || series == null || series.isBlank()) {
            return;
        }
        TabFillingRegistry.register(tab, () -> VariantStacks.build(item, series));
    }

    /**
     * 直接铺一个已经算好的 stack 列表进创造页（给「系列之外还想加单品」的内容模组用）。
     *
     * @param tab    目标创造页 key
     * @param stacks 惰性求值的 stack 列表
     */
    public static void registerStacks(@Nullable ResourceKey<CreativeModeTab> tab,
                                      @Nullable Supplier<List<ItemStack>> stacks) {
        if (tab == null || stacks == null) {
            return;
        }
        TabFillingRegistry.register(tab, stacks);
    }
}
