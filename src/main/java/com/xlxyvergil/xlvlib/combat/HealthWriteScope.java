package com.xlxyvergil.xlvlib.combat;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.xlxyvergil.xlvlib.shield.ShieldEngine;

/** An exact, single-use marker, with nested and exceptional writes restored. */
public final class HealthWriteScope {
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();
    private HealthWriteScope() { }

    public static void markedWrite(LivingEntity self, float value, Operation<Void> original) {
        HealthWriteScope.run(self, Mth.clamp(value, 0.0F, self.getMaxHealth()), () -> original.call(self, value));
    }
    public static void normalWrite(LivingEntity self, float value, Operation<Void> original) {
        float before = self.getHealth();
        if (value < before && ShieldEngine.INSTANCE.blocksHealthDamage(self)) return;
        markedWrite(self, value, original);
        if (!self.level().isClientSide && before <= self.getMaxHealth() && self.getHealth() < before) CombatRegistry.startCooldown(self);
    }

    /** Marks an administrative health change, not direct damage. */
    public static void setHealthManaged(LivingEntity entity, float value) {
        if (!Float.isFinite(value)) throw new IllegalArgumentException("Non-finite health");
        float clamped = Mth.clamp(value, 0.0F, entity.getMaxHealth());
        run(entity, clamped, () -> entity.setHealth(clamped));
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
