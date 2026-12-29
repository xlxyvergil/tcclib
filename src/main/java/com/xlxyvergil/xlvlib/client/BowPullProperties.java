package com.xlxyvergil.xlvlib.client;

import com.xlxyvergil.xlvlib.bow.BowEngine;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = "xlvlib", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BowPullProperties {
    private BowPullProperties() { }
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemProperties.register(Items.BOW, ResourceLocation.withDefaultNamespace("pull"),
                    (stack, level, entity, seed) -> {
                        if (entity == null || !entity.isUsingItem() || entity.getUseItem() != stack) return 0.0F;
                        int elapsed = stack.getUseDuration(entity) - entity.getUseItemRemainingTicks();
                        float progress = BowEngine.scaledBowTicks(elapsed, stack, entity) / 20.0F;
                        return Math.max(0.0F, Math.min(1.0F, progress));
                    });
            ItemProperties.register(Items.CROSSBOW, ResourceLocation.withDefaultNamespace("pull"),
                    (stack, level, entity, seed) -> {
                        if (entity == null || CrossbowItem.isCharged(stack) || !entity.isUsingItem()
                                || entity.getUseItem() != stack) return 0.0F;
                        int duration = BowEngine.crossbowChargeTicks(stack, entity);
                        if (duration <= 0) return 0.0F;
                        int elapsed = stack.getUseDuration(entity) - entity.getUseItemRemainingTicks();
                        return Math.max(0.0F, Math.min(1.0F, (float) elapsed / duration));
                    });
        });
    }
}
