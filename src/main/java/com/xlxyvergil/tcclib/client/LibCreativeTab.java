package com.xlxyvergil.tcclib.client;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.registry.LibContent;
import com.xlxyvergil.tcclib.riven.RivenData;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantStacks;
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

import java.util.List;


/**
 * TCCLib 自己的创造模式物品栏：只放库注册的公共设施（泰辛工作台、裂罅工作台、融合容器）。
 * 内容模组的改装件/裂罅等由各自模组的创造页展示。
 */
@EventBusSubscriber(modid = Tcclib.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class LibCreativeTab {

    /** 工作台 2 + 融合容器 1 + 未揭秘裂罅 1 + 1 张基础父卡。 */
    public static final int ENTRY_COUNT = 5;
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
                    output.accept(LibContent.RIVEN_UNIDENTIFIED.get());
                    List<ItemStack> stacks = ItemVariantStacks.build(LibContent.RIVEN.get(), RivenData.SERIES_ID);
                    for (ItemStack stack : stacks) {
                        if (stack.isEmpty()) {
                            continue;
                        }
                        if (stack.getCount() != 1) {
                            stack.setCount(1);
                        }
                        output.accept(LibRivenSamples.fill(stack));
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
        Tcclib.LOGGER.info("创造模式物品栏已注册: {} ({} 个条目)", TAB_ID, ENTRY_COUNT);
    }
}
