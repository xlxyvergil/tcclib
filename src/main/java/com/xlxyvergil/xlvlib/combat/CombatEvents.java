package com.xlxyvergil.xlvlib.combat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class CombatEvents {
    private CombatEvents() { }
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onHurt(LivingHurtEvent event) {
        if (!CombatRegistry.hasRules()) return;
        LivingEntity target = event.getEntity();
        if (!target.level().isClientSide && !target.isDeadOrDying() && event.getAmount() > 0.0F)
            event.setAmount(CombatRegistry.normal(target, event.getSource(), event.getAmount()));
    }
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onDamage(LivingDamageEvent event) {
        if (!CombatRegistry.hasRules()) return;
        LivingEntity target = event.getEntity();
        if (!target.level().isClientSide && !target.isDeadOrDying())
            event.setAmount(CombatRegistry.cooldown(target, event.getAmount()));
    }
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) { CombatRegistry.clearCooldowns(); }
}
