package com.xlxyvergil.xlvlib.combat;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

/** An exact, single-use marker, with nested and exceptional writes restored. */
public final class HealthWriteScope {
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();
    private HealthWriteScope() { }

    public static void markedWrite(LivingEntity self, float value, Operation<Void> original) {
        if (!CombatRegistry.hasRules()) { original.call(self, value); return; }
        HealthWriteScope.run(self, Mth.clamp(value, 0.0F, self.getMaxHealth()), () -> original.call(self, value));
    }
    public static void normalWrite(LivingEntity self, float value, Operation<Void> original) {
        if (!CombatRegistry.hasRules()) { original.call(self, value); return; }
        float before = self.getHealth();
        markedWrite(self, value, original);
        if (!self.level().isClientSide && before <= self.getMaxHealth() && self.getHealth() < before) CombatRegistry.startCooldown(self);
    }

    public static void run(Object entity, float expected, Runnable write) {
        Frame previous = CURRENT.get();
        CURRENT.set(new Frame(entity, expected));
        try { write.run(); } finally {
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }
    public static boolean consume(Object entity, float value) {
        Frame frame = CURRENT.get();
        if (frame == null || frame.consumed || frame.entity != entity
                || Float.floatToRawIntBits(frame.expected) != Float.floatToRawIntBits(value)) return false;
        frame.consumed = true;
        return true;
    }
    private static final class Frame {
        final Object entity;
        final float expected;
        boolean consumed;
        Frame(Object entity, float expected) { this.entity = entity; this.expected = expected; }
    }
}
