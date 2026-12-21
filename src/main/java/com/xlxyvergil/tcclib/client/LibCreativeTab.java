package com.xlxyvergil.tcclib.client;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.registry.LibContent;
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
 * TCCLib 自己的创造模式物品栏：只放库注册的公共设施（泰辛工作台、裂罅工作台、融合容器）。
 * 裂罅卡、未揭秘裂罅与样品由内容模组的创造页展示，本页不提供。
 */
@EventBusSubscriber(modid = Tcclib.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class LibCreativeTab {

    /** 工作台 2 + 融合容器 1。 */
    public static final int ENTRY_COUNT = 3;
    public static final ResourceLocation TAB_ID = ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "main");
    public static final ResourceKey<CreativeModeTab> TAB_KEY =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, TAB_ID);

    private LibCreativeTab() {
    }

    private static CreativeModeTab create() {
        return CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.tcclib.main"))
                .icon(() -> new ItemStack(LibContent.FUSION_VESSEL.get()))
                .withTabsBefore(CreativeModeTabs.COMBAT)
                .withTabsAfter(CreativeModeTabs.FOOD_AND_DRINKS)
                .displayItems((parameters, output) -> {
                    output.accept(LibContent.TESHIN_WORKBENCH_ITEM.get());
                    output.accept(LibContent.RIVEN_WORKBENCH_ITEM.get());
                    output.accept(LibContent.FUSION_VESSEL.get());
                })
                .build();
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        if (!event.getRegistryKey().equals(Registries.CREATIVE_MODE_TAB)) {
            return;
        }
        event.register(Registries.CREATIVE_MODE_TAB, TAB_ID, LibCreativeTab::create);
        Tcclib.LOGGER.info("创造模式物品栏已注册: {} ({} 个条目)", TAB_ID, ENTRY_COUNT);
    }
}
