package com.xlxyvergil.xlvlib.shield;

/** Pure server-side state transitions. Platform lifecycle and damage hooks must drive this class. */
final class ShieldMachine {
    enum HitResult { PASS, ABSORBED, BREAK, BREAK_NO_GATE, GATED }

    private final ShieldState state;

    ShieldMachine(ShieldState state) {
        this.state = state;
    }

    void clampCapacity(double capacity) {
        state.current = Math.min(ShieldMath.bounded(state.current, ShieldMath.MAX_CAPACITY),
                ShieldMath.bounded(capacity, ShieldMath.MAX_CAPACITY));
        if (state.current <= 0.0) state.gateReady = false;
    }

    void setCurrent(double value, double capacity) {
        double previous = state.current;
        double maximum = ShieldMath.bounded(capacity, ShieldMath.MAX_CAPACITY);
        state.current = Math.min(ShieldMath.bounded(value, ShieldMath.MAX_CAPACITY), maximum);
        if (state.current <= 0.0) state.gateReady = false;
        else if (maximum > 0.0 && previous < state.current && state.current == maximum)
            state.gateReady = true;
    }

    void add(double value, double capacity) {
        double previous = state.current;
        double next = previous + value;
        if (Double.isNaN(next)) next = 0.0;
        else if (next == Double.POSITIVE_INFINITY) next = ShieldMath.MAX_CAPACITY;
        setCurrent(next, capacity);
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

    /** Replaces the remaining gate time relative to now. Non-positive or oversized values are clamped/cleared. */
    void setGateTicks(long now, int ticks) {
        int clamped = ShieldMath.clampGateTicks(ticks);
        if (clamped <= 0) {
            state.gateEndPending = false;
            state.gateEndTick = now;
            return;
        }
        state.gateEndTick = now > Long.MAX_VALUE - clamped ? Long.MAX_VALUE : now + clamped;
        state.gateEndPending = true;
    }

    /** Convenience for normal hits where the clamp capacity and the gate capacity are the same. */
    HitResult hit(long now, double amount, double capacity, double multiplier, double delay, double extraDelay) {
        return hit(now, amount, capacity, capacity, multiplier, delay, extraDelay);
    }

    /**
     * Call only after pre-hit cancellation and existing cooldown checks have completed.
     * clampCapacity preserves the legacy equipment-wait path; gateCapacity is always the attribute maximum.
     */
    HitResult hit(long now, double amount, double clampCapacity, double gateCapacity,
                  double multiplier, double delay, double extraDelay) {
        if (!Double.isFinite(amount) || amount <= 0.0) return HitResult.PASS;
        if (gateActive(now)) return HitResult.GATED;
        clampCapacity(clampCapacity);
        state.hasLastHit = true;
        state.lastHitTick = now;
        if (state.current <= 0.0) return HitResult.PASS;
        if (amount < state.current) {
            state.current -= amount;
            return HitResult.ABSORBED;
        }
        state.current = 0.0;
        state.depleted = true;
        boolean gateAllowed = state.gateReady;
        state.gateReady = false;
        state.hasLastEmpty = true;
        state.lastEmptyTick = now;
        if (gateAllowed) {
            int ticks = ShieldMath.gateTicks(gateCapacity);
            if (ticks > 0) {
                state.gateEndTick = now > Long.MAX_VALUE - ticks ? Long.MAX_VALUE : now + ticks;
                state.gateEndPending = true;
                return HitResult.BREAK;
            }
        }
        state.gateEndPending = false;
        state.gateEndTick = now;
        return HitResult.BREAK_NO_GATE;
    }

    /** Remaining damage passed to health after a hit result; only an ungated break lets overflow through. */
    static float remainingDamage(HitResult result, float amount, double shieldBefore) {
        switch (result) {
            case ABSORBED, BREAK, GATED:
                return 0.0F;
            case BREAK_NO_GATE:
                double remaining = (double) amount - shieldBefore;
                if (!(remaining > 0.0)) return 0.0F;
                return remaining >= amount ? amount : (float) remaining;
            case PASS:
            default:
                return amount;
        }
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
        if (state.current == ShieldMath.bounded(capacity, ShieldMath.MAX_CAPACITY)) state.gateReady = true;
        state.depleted = false;
        return true;
    }
}
