package com.xlxyvergil.xlvlib.combat;

import com.xlxyvergil.xlvlib.event.LifeStealOverhealHandler;
import com.xlxyvergil.xlvlib.shield.ShieldEngine;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class CombatEvents {
    private CombatEvents() { }
    /** Process damage after armor, magic and absorption, before health is reduced. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        float amount = event.getAmount();
        if (event.isCanceled() || target.level().isClientSide || target.isDeadOrDying()
                || !Float.isFinite(amount) || amount <= 0.0F) return;
        if (CombatRegistry.hasRules()) amount = CombatRegistry.normal(target, source, amount);
        if (Float.isFinite(amount) && amount > 0.0F) amount = ShieldEngine.INSTANCE.normalHit(target, source, amount);
        event.setAmount(amount);
        if (Float.isFinite(amount) && amount > 0.0F) LifeStealOverhealHandler.onNormalDamage(target, source, amount);
    }
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) { CombatRegistry.clearCooldowns(); }
}
