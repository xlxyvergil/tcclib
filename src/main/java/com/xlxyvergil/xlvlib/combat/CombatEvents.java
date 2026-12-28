package com.xlxyvergil.xlvlib.combat;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

public final class CombatEvents {
    private CombatEvents() { }
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (!CombatRegistry.hasRules()) return;
        LivingEntity target = event.getEntity();
        if (!target.level().isClientSide && !target.isDeadOrDying() && event.getAmount() > 0.0F) {
            float amount = CombatRegistry.normal(target, event.getSource(), event.getAmount());
            event.setAmount(CombatRegistry.cooldown(target, amount));
        }
    }
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) { CombatRegistry.clearCooldowns(); }
}
