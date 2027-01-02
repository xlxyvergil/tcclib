package com.xlxyvergil.xlvlib.shield;

import java.util.Objects;
import net.minecraft.world.entity.LivingEntity;

/** Server-authoritative shield API. Mutations are not damage and never open a gate unless explicitly requested. */
public final class ShieldApi {
    /** Hard upper bound for a shield gate, in ticks. */
    public static final int MAX_GATE_TICKS = ShieldMath.MAX_GATE_TICKS;

    /** Platform engine contract. Implementations enforce server-side and server-thread access. */
    public interface Backend {
        ShieldSnapshot snapshot(LivingEntity entity);
        void setCurrent(LivingEntity entity, double value);
        void add(LivingEntity entity, double amount);
        void setGateTicks(LivingEntity entity, int ticks);
        void addListener(ShieldListener listener);
        void removeListener(ShieldListener listener);
    }

    private static Backend backend;
    private ShieldApi() { }

    /** Called once by the library engine during initialization. */
    public static synchronized void installBackend(Backend implementation) {
        Objects.requireNonNull(implementation, "implementation");
        if (backend != null) throw new IllegalStateException("Shield backend already installed");
        backend = implementation;
    }

    private static synchronized Backend backend() {
        if (backend == null) throw new IllegalStateException("Shield backend is not initialized");
        return backend;
    }

    public static ShieldSnapshot snapshot(LivingEntity entity) {
        return backend().snapshot(Objects.requireNonNull(entity, "entity"));
    }
    public static void setCurrent(LivingEntity entity, double value) {
        requireFinite(value);
        backend().setCurrent(Objects.requireNonNull(entity, "entity"), value);
    }
    public static void add(LivingEntity entity, double amount) {
        requireFinite(amount);
        backend().add(Objects.requireNonNull(entity, "entity"), amount);
    }
    /**
     * Replaces (never extends) the entity's current shield gate with a remaining duration of
     * {@code ticks} from now. Values &lt;= 0 clear the gate; values above MAX_GATE_TICKS are clamped.
     * Server main thread only. Does not modify shield current/capacity and never deals damage.
     * Safe to call from any ShieldListener callback, including BREAK: the change is persisted and
     * the final state is delivered to listeners/sync without recursive notification.
     */
    public static void setGateTicks(LivingEntity entity, int ticks) {
        backend().setGateTicks(Objects.requireNonNull(entity, "entity"), ShieldMath.clampGateTicks(ticks));
    }
    /**
     * Convenience for {@link #setGateTicks}: converts seconds with ceil(20 * seconds) and clamps.
     * Non-finite values are rejected; values &lt;= 0 clear the gate.
     */
    public static void setGateSeconds(LivingEntity entity, double seconds) {
        if (!Double.isFinite(seconds)) throw new IllegalArgumentException("Non-finite gate duration");
        backend().setGateTicks(Objects.requireNonNull(entity, "entity"), ShieldMath.gateTicksFromSeconds(seconds));
    }
    public static void addListener(ShieldListener listener) { backend().addListener(Objects.requireNonNull(listener, "listener")); }
    public static void removeListener(ShieldListener listener) { backend().removeListener(Objects.requireNonNull(listener, "listener")); }
    private static void requireFinite(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Non-finite shield amount");
    }
}
