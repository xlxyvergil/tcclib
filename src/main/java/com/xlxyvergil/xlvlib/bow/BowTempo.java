package com.xlxyvergil.xlvlib.bow;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "xlvlib")
public final class BowTempo {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("xlvlib", "bow_tempo");
    private static final Map<LivingEntity, Integer> REMAINING = new WeakHashMap<>();
    private BowTempo() { }
    public static void apply(LivingEntity shooter, double speed, int ticks) {
        if (shooter.level().isClientSide || speed <= 0 || ticks <= 0 || !Double.isFinite(speed)) return;
        AttributeInstance attribute = shooter.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute == null) return;
        attribute.removeModifier(ID);
        attribute.addTransientModifier(new AttributeModifier(ID, speed, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        REMAINING.put(shooter, ticks);
    }
    private static void clear(LivingEntity entity) {
        REMAINING.remove(entity);
        AttributeInstance attribute = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute != null) attribute.removeModifier(ID);
    }
    @SubscribeEvent public static void tick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity e) || e.level().isClientSide) return;
        Integer left = REMAINING.get(e);
        if (left != null) { if (left <= 1) clear(e); else REMAINING.put(e, left - 1); }
    }
    @SubscribeEvent public static void death(LivingDeathEvent event) { clear(event.getEntity()); }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof LivingEntity e) clear(e);
    }
}
