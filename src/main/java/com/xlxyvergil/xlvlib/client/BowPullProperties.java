package com.xlxyvergil.xlvlib.client;

import com.xlxyvergil.xlvlib.bow.BowEngine;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = "xlvlib", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BowPullProperties {
    private BowPullProperties() { }
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemProperties.register(Items.BOW, new ResourceLocation("pull"), (stack, level, entity, seed) -> {
                if (entity == null || !entity.isUsingItem() || entity.getUseItem() != stack) return 0.0F;
                int elapsed = stack.getUseDuration() - entity.getUseItemRemainingTicks();
                float progress = BowEngine.scaledBowTicks(elapsed, stack, entity) / 20.0F;
                return Math.max(0.0F, Math.min(1.0F, progress));
            });
            ItemProperties.register(Items.CROSSBOW, new ResourceLocation("pull"), (stack, level, entity, seed) -> {
                if (entity == null || CrossbowItem.isCharged(stack) || !entity.isUsingItem()
                        || entity.getUseItem() != stack) return 0.0F;
                int duration = BowEngine.crossbowChargeTicks(stack, entity);
                if (duration <= 0) return 0.0F;
                int elapsed = duration + 3 - entity.getUseItemRemainingTicks();
                return Math.max(0.0F, Math.min(1.0F, (float) elapsed / duration));
            });
        });
    }
}
