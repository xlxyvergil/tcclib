package com.xlxyvergil.xlvlib.shield;

/** Pure server-side state transitions. Platform lifecycle and damage hooks must drive this class. */
final class ShieldMachine {
    enum HitResult { PASS, ABSORBED, BREAK, GATED }

    private final ShieldState state;

    ShieldMachine(ShieldState state) {
        this.state = state;
    }

    void clampCapacity(double capacity) {
        state.current = Math.min(ShieldMath.bounded(state.current, ShieldMath.MAX_CAPACITY),
                ShieldMath.bounded(capacity, ShieldMath.MAX_CAPACITY));
    }

    void setCurrent(double value, double capacity) {
        state.current = Math.min(ShieldMath.bounded(value, ShieldMath.MAX_CAPACITY),
                ShieldMath.bounded(capacity, ShieldMath.MAX_CAPACITY));
    }

    void add(double value, double capacity) {
        double previous = state.current;
        double next = previous + value;
        if (Double.isNaN(next)) next = 0.0;
        else if (next == Double.POSITIVE_INFINITY) next = ShieldMath.MAX_CAPACITY;
        setCurrent(next, capacity);
        if (state.current > previous) state.peak = Math.max(state.peak, state.current);
    }

    boolean gateActive(long now) {
        return state.gateEndPending && now < state.gateEndTick;
    }

    /** Returns true exactly once at the end of a previously opened gate. */
    boolean expireGate(long now) {
        if (!state.gateEndPending || now < state.gateEndTick) return false;
        state.gateEndPending = false;
        return true;
    }

    /** Call only after pre-hit cancellation and existing cooldown checks have completed. */
    HitResult hit(long now, double amount, double capacity, double reduction) {
        if (!Double.isFinite(amount) || amount <= 0.0) return HitResult.PASS;
        clampCapacity(capacity);
        state.hasLastHit = true;
        state.lastHitTick = now;
        if (gateActive(now)) return HitResult.GATED;
        if (state.current <= 0.0) return HitResult.PASS;
        double damage = ShieldMath.shieldDamage(amount, reduction);
        if (damage < state.current) {
            state.current -= damage;
            return HitResult.ABSORBED;
        }
        state.current = 0.0;
        state.depleted = true;
        int ticks = ShieldMath.gateTicks(state.peak);
        state.peak = 0.0;
        if (ticks > 0) {
            state.gateEndTick = now > Long.MAX_VALUE - ticks ? Long.MAX_VALUE : now + ticks;
            state.gateEndPending = true;
        }
        return HitResult.BREAK;
    }

    boolean tick(long now, double capacity, double multiplier, double delay, double extraDelay) {
        clampCapacity(capacity);
        if (state.current >= ShieldMath.bounded(capacity, ShieldMath.MAX_CAPACITY)) return false;
        if (state.hasLastHit) {
            long elapsed = now - state.lastHitTick;
            if (elapsed < 0 || elapsed < ShieldMath.regenDelayTicks(delay, extraDelay, state.depleted)) return false;
        }
        double increment = ShieldMath.regenPerTick(capacity, multiplier);
        if (!(increment > 0.0)) return false;
        double previous = state.current;
        state.current = Math.min(ShieldMath.bounded(capacity, ShieldMath.MAX_CAPACITY), previous + increment);
        if (state.current <= previous) return false;
        state.peak = Math.max(state.peak, state.current);
        state.depleted = false;
        return true;
    }
}
