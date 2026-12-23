package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

import com.xlxyvergil.tcclib.client.fx.api.FxInstanceId;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailSpec;

import java.util.Optional;

/**
 * Explicit, read-only definition lookup injected into the render backend. {@code FxRibbonView}
 * deliberately does not carry {@code smooth} (or the other authored trail inputs), so rendering
 * reads the immutable {@link FxTrailSpec} through this narrow port keyed by the view's
 * {@code (instanceId, emitterId)}. Implementations must never mutate definitions, must be cheap
 * (the renderer caches per-frame results) and must not reflect into kernel internals.
 *
 * <p>Callers that own an {@code FxRuntime} can use {@link #from(com.xlxyvergil.tcclib.client.fx.api.FxRuntime)}.</p>
 */
@FunctionalInterface
public interface FxRenderDefinitionResolver {

    /** Returns the trail spec of one emitter of one live instance, or empty when unknown. */
    Optional<FxTrailSpec> trailSpec(FxInstanceId instanceId, String emitterId);

    /** Resolver over a live runtime's read-only registries (instance handles -> definition -> emitter). */
    static FxRenderDefinitionResolver from(com.xlxyvergil.tcclib.client.fx.api.FxRuntime runtime) {
        return new FxRuntimeDefinitionResolver(runtime);
    }
}
