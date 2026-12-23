package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Stable handle to one emitter/beam component of an effect instance. Starting, renewing, emitting
 * once or stopping this handle affects no sibling component or other host instance.
 */
public interface FxComponentHandle {

    String componentId();

    FxComponentState state();

    /** True only while emission is enabled for this component. */
    boolean isActive();

    /** Idempotently starts/resumes this component. Restart semantics after STOPPED are explicit. */
    void start();

    /** Extends this component's host lease by {@code ticks} client ticks (续命 / looping windows). */
    void renew(long ticks);

    /** Requests one one-shot emission event for this component (for example one burst wave). */
    void emitOnce();

    /** Stops emission normally (RESIDUAL_FADE) or discards component state immediately. */
    void stop(FxStopMode mode);
}
