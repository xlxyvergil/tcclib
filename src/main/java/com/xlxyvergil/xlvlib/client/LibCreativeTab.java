package com.xlxyvergil.xlvlib.client;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.registry.LibContent;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * XLVLib 自己的创造模式物品栏：只放库注册的公共设施（泰辛工作台、裂罅工作台、融合容器）。
 * 裂罅卡、未揭秘裂罅与样品由内容模组的创造页展示，本页不提供。
 */
@EventBusSubscriber(modid = Xlvlib.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class LibCreativeTab {

    /** 工作台 2 + 融合容器 1。 */
    public static final int ENTRY_COUNT = 6;
    public static final ResourceLocation TAB_ID = ResourceLocation.fromNamespaceAndPath(Xlvlib.MODID, "main");
    public static final ResourceKey<CreativeModeTab> TAB_KEY =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, TAB_ID);

    private LibCreativeTab() {
    }

    private static CreativeModeTab create() {
        return CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.xlvlib.main"))
                .icon(() -> new ItemStack(LibContent.FUSION_VESSEL.get()))
                // 不声明与其它创造页的相对顺序：原 withTabsBefore(COMBAT)+withTabsAfter(FOOD_AND_DRINKS)
                // 在独立服务端启动时触发拓扑排序 CyclePresentException，去掉约束后按注册顺序排到最后。
                .displayItems((parameters, output) -> {
                    output.accept(LibContent.TESHIN_WORKBENCH_ITEM.get());
                    output.accept(LibContent.RIVEN_WORKBENCH_ITEM.get());
                    output.accept(LibContent.FUSION_VESSEL.get());
                    output.accept(LibContent.RIFT_SILVER.get());
                    // 改装材料（原 XLCC 创造页入口迁入，独立 XLVLib / 其他扩展均可获得）
                    output.accept(LibContent.OROKIN_CATALYST.get());
                    output.accept(LibContent.FORMA.get());
                    output.accept(LibContent.RIVEN_UNIDENTIFIED.get());
                    for (var entry : com.xlxyvergil.xlvlib.riven.RivenDisplaySnapshot.snapshot()) {
                        output.accept(entry.sample());
                    }
                })
                .build();
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        if (!event.getRegistryKey().equals(Registries.CREATIVE_MODE_TAB)) {
            return;
        }
        event.register(Registries.CREATIVE_MODE_TAB, TAB_ID, LibCreativeTab::create);
        Xlvlib.LOGGER.info("创造模式物品栏已注册: {} ({} 个条目)", TAB_ID, ENTRY_COUNT);
    }
}
