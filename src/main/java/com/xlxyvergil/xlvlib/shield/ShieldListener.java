package com.xlxyvergil.xlvlib.shield;

import net.minecraft.world.entity.LivingEntity;

/** Invoked on the server thread only for actual changes or a gate edge. */
@FunctionalInterface
public interface ShieldListener {
    enum Reason { HIT, BREAK, REGEN, CAPACITY, MANUAL, GATE_END }
    void onShieldChanged(LivingEntity entity, Reason reason, ShieldSnapshot before, ShieldSnapshot after);
}
