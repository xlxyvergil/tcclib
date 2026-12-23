package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

import com.xlxyvergil.tcclib.client.fx.api.FxComponentHandle;
import com.xlxyvergil.tcclib.client.fx.api.FxComponentState;
import com.xlxyvergil.tcclib.client.fx.api.FxStopMode;

import java.util.Objects;

/**
 * Shared lifecycle/lease state of one emitter or beam component. Emission is ACTIVE only while
 * started; a normal stop or lease expiry enters RESIDUAL (existing particles/ribbons keep being
 * simulated) until every residual is gone, then STOPPED. HARD_DISCARD removes all state at once.
 *
 * <p>Lease protocol: {@code start()} activates with an unlimited lease. A host that wants a
 * keep-alive lease calls {@code renew(ticks)}; the first renew on an unlimited lease sets the
 * remaining lease to {@code ticks}, later renews add to it. One client tick consumes one tick of
 * lease; when the lease is exhausted before a tick the component enters RESIDUAL for that tick.</p>
 */
abstract class FxComponentBase implements FxComponentHandle {

    final FxInstanceImpl instance;
    final String id;
    FxComponentState state = FxComponentState.STOPPED;
    long leaseRemaining = -1L;

    FxComponentBase(FxInstanceImpl instance, String id) {
        this.instance = instance;
        this.id = id;
    }

    @Override
    public String componentId() {
        return id;
    }

    @Override
    public FxComponentState state() {
        return state;
    }

    @Override
    public boolean isActive() {
        return state == FxComponentState.ACTIVE;
    }

    protected abstract boolean enabledInDefinition();

    protected abstract void onStart();

    protected abstract void onActiveTick();

    protected abstract void onEmitOnce();

    protected abstract void onResidualEntry(boolean fromLeaseExpiry);

    protected abstract void onHardDiscard();

    @Override
    public void start() {
        if (!enabledInDefinition()) {
            throw new IllegalStateException("component '" + id + "' is disabled in its definition and stays dormant");
        }
        if (state == FxComponentState.ACTIVE) return;
        state = FxComponentState.ACTIVE;
        leaseRemaining = -1L;
        instance.engaged = true;
        onStart();
    }

    @Override
    public void renew(long ticks) {
        if (ticks < 0L) throw new IllegalArgumentException("ticks must be >= 0: " + ticks);
        if (state != FxComponentState.ACTIVE) return;
        if (leaseRemaining < 0L) {
            leaseRemaining = ticks;
        } else if (Long.MAX_VALUE - leaseRemaining < ticks) {
            leaseRemaining = Long.MAX_VALUE;
        } else {
            leaseRemaining += ticks;
        }
    }

    @Override
    public void emitOnce() {
        if (state != FxComponentState.ACTIVE) return;
        onEmitOnce();
    }

    @Override
    public void stop(FxStopMode mode) {
        Objects.requireNonNull(mode, "mode");
        instance.engaged = true;
        if (mode == FxStopMode.HARD_DISCARD) {
            state = FxComponentState.STOPPED;
            leaseRemaining = -1L;
            onHardDiscard();
            instance.afterComponentStopped();
            return;
        }
        if (state == FxComponentState.ACTIVE) enterResidual(false);
    }

    void enterResidual(boolean fromLeaseExpiry) {
        if (state != FxComponentState.ACTIVE) return;
        state = FxComponentState.RESIDUAL;
        leaseRemaining = -1L;
        onResidualEntry(fromLeaseExpiry);
    }

    /** One scene tick. Lease expiry is checked before the component's active work. */
    void tickComponent() {
        if (state != FxComponentState.ACTIVE) return;
        if (leaseRemaining == 0L) {
            enterResidual(true);
            return;
        }
        if (leaseRemaining > 0L) leaseRemaining--;
        onActiveTick();
    }
}
