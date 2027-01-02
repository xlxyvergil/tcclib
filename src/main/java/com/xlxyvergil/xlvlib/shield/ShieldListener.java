package com.xlxyvergil.xlvlib.shield;

import net.minecraft.world.entity.LivingEntity;

/**
 * Invoked on the server thread only for actual changes or a gate edge.
 * BREAK means the break actually opened a gate; BREAK_NO_GATE means recovery rules denied it.
 * GATE_SET reports a gate duration change requested through the API.
 */
@FunctionalInterface
public interface ShieldListener {
    enum Reason { HIT, BREAK, BREAK_NO_GATE, REGEN, CAPACITY, MANUAL, GATE_SET, GATE_END }
    void onShieldChanged(LivingEntity entity, Reason reason, ShieldSnapshot before, ShieldSnapshot after);
}
