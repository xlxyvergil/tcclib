package com.xlxyvergil.xlvlib.bow;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server-only, nonpersistent and nonstacking movement boost refreshed by a headshot. */
@Mod.EventBusSubscriber(modid = "xlvlib")
public final class BowTempo {
    private static final UUID ID = UUID.fromString("70fe306b-82f2-4cb7-91bc-7369d1f9d6e8");
    private static final Map<LivingEntity, Integer> REMAINING = new WeakHashMap<>();
    private BowTempo() { }

    public static void apply(LivingEntity shooter, double speed, int ticks) {
        if (shooter.level().isClientSide || speed <= 0 || ticks <= 0 || !Double.isFinite(speed)) return;
        AttributeInstance attribute = shooter.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute == null) return;
        attribute.removeModifier(ID);
        attribute.addTransientModifier(new AttributeModifier(ID, "xlvlib bow tempo", speed,
                AttributeModifier.Operation.MULTIPLY_TOTAL));
        REMAINING.put(shooter, ticks);
    }

    private static void clear(LivingEntity entity) {
        REMAINING.remove(entity);
        AttributeInstance attribute = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute != null) attribute.removeModifier(ID);
    }

    @SubscribeEvent public static void tick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Integer left = REMAINING.get(e);
        if (left != null) {
            if (left <= 1) clear(e); else REMAINING.put(e, left - 1);
        }
    }
    @SubscribeEvent public static void death(LivingDeathEvent event) { clear(event.getEntity()); }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof LivingEntity e) clear(e);
    }
}
