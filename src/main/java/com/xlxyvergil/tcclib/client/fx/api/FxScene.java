package com.xlxyvergil.tcclib.client.fx.api;

import java.util.List;
import java.util.Optional;

/**
 * State container for exactly one world incarnation. All mutable endpoints, emission counters,
 * particles, ribbons, GPU references and leases live here per host/instance; definitions are shared.
 */
public interface FxScene {

    FxWorldId worldId();

    /**
     * Ensures an instance for (host, effectId): returns the existing live handle or creates one.
     * Callers decide whether to start/renew components according to their own host state machine.
     */
    FxEffectHandle ensure(FxHostKey host, FxEffectId effectId);

    Optional<FxEffectHandle> find(FxHostKey host, FxEffectId effectId);

    List<FxEffectHandle> handles();

    List<FxEffectHandle> handlesFor(FxHostKey host);

    boolean isEmpty();

    /** Stops every component of {@code handle} with the given mode. */
    void stop(FxEffectHandle handle, FxStopMode mode);

    /** Stops all effect instances hosted at one block position (demolition/reorientation). */
    void stopHost(FxHostKey host, FxStopMode mode);

    /** Stops every instance in this world scene; RESIDUAL_FADE may keep draining during ticks. */
    void stopAll(FxStopMode mode);

    /**
     * Culls hosts outside the horizontal/vertical block-distance limits around a viewpoint.
     * Horizontal distance is measured in the X/Z plane, vertical distance along Y.
     *
     * @return number of instances that entered the requested stop mode
     */
    int cullBeyond(FxVec3 viewpoint, double maxHorizontalDistance, double maxVerticalDistance, FxStopMode mode);
}
