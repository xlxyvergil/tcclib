package com.xlxyvergil.xlvlib.shield;

import java.util.Objects;
import net.minecraft.world.entity.LivingEntity;

/** Server-authoritative shield API. Mutations are not damage and never open a gate. */
public final class ShieldApi {
    /** Platform engine contract. Implementations enforce server-side and server-thread access. */
    public interface Backend {
        ShieldSnapshot snapshot(LivingEntity entity);
        void setCurrent(LivingEntity entity, double value);
        void add(LivingEntity entity, double amount);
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
    public static void addListener(ShieldListener listener) { backend().addListener(Objects.requireNonNull(listener, "listener")); }
    public static void removeListener(ShieldListener listener) { backend().removeListener(Objects.requireNonNull(listener, "listener")); }
    private static void requireFinite(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Non-finite shield amount");
    }
}
