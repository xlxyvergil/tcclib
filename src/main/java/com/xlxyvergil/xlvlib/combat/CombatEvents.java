package com.xlxyvergil.xlvlib.combat;

import com.xlxyvergil.xlvlib.event.LifeStealOverhealHandler;
import com.xlxyvergil.xlvlib.shield.ShieldEngine;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

public final class CombatEvents {
    private CombatEvents() { }
    /** Process damage after armor and magic mitigation, before absorption and health. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        float amount = event.getNewDamage();
        if (target.level().isClientSide || target.isDeadOrDying() || !Float.isFinite(amount) || amount <= 0.0F) return;
        if (CombatRegistry.hasRules()) amount = CombatRegistry.normal(target, source, amount);
        if (Float.isFinite(amount) && amount > 0.0F) amount = ShieldEngine.INSTANCE.normalHit(target, source, amount);
        event.setNewDamage(amount);
        if (Float.isFinite(amount) && amount > 0.0F) LifeStealOverhealHandler.onNormalDamage(target, source, amount);
    }
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) { CombatRegistry.clearCooldowns(); }
}
