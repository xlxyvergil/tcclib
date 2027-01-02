package com.xlxyvergil.xlvlib.client;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.registry.LibContent;
import com.xlxyvergil.xlvlib.riven.RivenDisplaySnapshot;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * XLVLib 自己的创造模式物品栏：公共设施（泰辛工作台、裂罅工作台、融合容器）、公共改装材料、
 * 未揭秘裂罅与同步得到的裂罅展示样品。
 *
 * <p>页的注册、页内条目排序与页间位置全部由 {@link LibCreativeTabs} 统一处理：本类只声明
 * 标题、图标与要展示的条目，不手写 {@code withTabsBefore/withTabsAfter} 或排序代码。</p>
 */
public final class LibCreativeTab {

    /** 工作台 2 + 融合容器 1。 */
    public static final int ENTRY_COUNT = 6;
    public static final ResourceLocation TAB_ID = ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "main");
    public static final ResourceKey<CreativeModeTab> TAB_KEY =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, TAB_ID);

    private LibCreativeTab() {
    }

    /** 由 {@link Xlvlib} 构造器调用：把本库创造页登记进 Lib 的统一页表。 */
    public static void register() {
        LibCreativeTabs.register(TAB_ID, LibCreativeTabs.ORDER_LIB,
                builder -> builder
                        .title(Component.translatable("itemGroup.xlvlib.main"))
                        .icon(() -> new ItemStack(LibContent.FUSION_VESSEL.get())),
                LibCreativeTab::entries);
    }

    private static List<ItemStack> entries() {
        List<ItemStack> stacks = new ArrayList<>();
        stacks.add(new ItemStack(LibContent.TESHIN_WORKBENCH_ITEM.get()));
        stacks.add(new ItemStack(LibContent.RIVEN_WORKBENCH_ITEM.get()));
        stacks.add(new ItemStack(LibContent.FUSION_VESSEL.get()));
        stacks.add(new ItemStack(LibContent.RIFT_SILVER.get()));
        // 改装材料（独立入口，独立 XLVLib / 其他扩展均可获得）
        stacks.add(new ItemStack(LibContent.OROKIN_CATALYST.get()));
        stacks.add(new ItemStack(LibContent.FORMA.get()));
        stacks.add(new ItemStack(LibContent.RIVEN_UNIDENTIFIED.get()));
        for (var entry : RivenDisplaySnapshot.snapshot()) {
            stacks.add(entry.sample());
        }
        return stacks;
    }
}
