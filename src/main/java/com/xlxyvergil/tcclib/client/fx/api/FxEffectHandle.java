package com.xlxyvergil.tcclib.client.fx.api;

import java.util.List;
import java.util.Optional;

/**
 * Handle to one isolated effect instance for a host and immutable definition. The host facade
 * supplies dynamic anchors and host pose from existing business/math code; the runtime never
 * recomputes business timers such as WorkbenchCoreMath or the altar ritual schedule.
 */
public interface FxEffectHandle {

    FxInstanceId id();

    FxEffectId effectId();

    FxHostKey host();

    /** True until hard-discarded or naturally drained after a normal stop. */
    boolean isAlive();

    FxComponentState state(String componentId);

    List<String> componentIds();

    /**
     * Resolves a component handle by its definition id (emitter or beam).
     *
     * @throws IllegalArgumentException if the definition has no such component
     * @throws IllegalStateException if this handle is no longer alive
     */
    FxComponentHandle component(String componentId);

    /** Binds/updates a named world-space anchor used by beams or anchored emitters. */
    void setAnchor(String anchorId, FxVec3 worldPosition);

    Optional<FxVec3> anchor(String anchorId);

    /** Updates the host world pose used by LOCAL particles/specs; WORLD particles keep birth pose. */
    void setHostTransform(FxTransform worldTransform);

    /** Renews every active component's lease by {@code ticks} client ticks. */
    void renew(long ticks);

    /** One-shot emission request applied to all active components of this effect. */
    void emitOnce();

    void stopAll(FxStopMode mode);
}
