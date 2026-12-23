package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectHandle;
import com.xlxyvergil.tcclib.client.fx.api.FxInstanceId;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleEmitter;
import com.xlxyvergil.tcclib.client.fx.api.FxRuntime;
import com.xlxyvergil.tcclib.client.fx.api.FxScene;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailSpec;

import java.util.Objects;
import java.util.Optional;

/**
 * Read-only resolver over the public {@link FxRuntime} / {@link FxScene} handle API: it finds the
 * live handle whose {@code FxInstanceId} matches, then the immutable definition and emitter spec.
 * No kernel internal type is referenced and nothing is cached across frames here (the render
 * backend caches per frame while building geometry).
 */
public final class FxRuntimeDefinitionResolver implements FxRenderDefinitionResolver {

    private final FxRuntime runtime;
    private FxInstanceId lastId;
    private FxEffectDefinition lastDefinition;

    public FxRuntimeDefinitionResolver(FxRuntime runtime) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
    }

    @Override
    public Optional<FxTrailSpec> trailSpec(FxInstanceId instanceId, String emitterId) {
        Objects.requireNonNull(instanceId, "instanceId");
        Objects.requireNonNull(emitterId, "emitterId");
        FxEffectDefinition def = definitionFor(instanceId);
        if (def == null) return Optional.empty();
        for (FxParticleEmitter emitter : def.particleEmitters()) {
            if (emitter.id().equals(emitterId)) return emitter.trail();
        }
        return Optional.empty();
    }

    private FxEffectDefinition definitionFor(FxInstanceId instanceId) {
        if (instanceId.equals(lastId) && lastDefinition != null) return lastDefinition;
        for (FxScene scene : runtime.openScenes()) {
            for (FxEffectHandle handle : scene.handles()) {
                if (handle.id().equals(instanceId)) {
                    FxEffectDefinition def = runtime.definition(handle.effectId()).orElse(null);
                    if (def != null) {
                        lastId = instanceId;
                        lastDefinition = def;
                    }
                    return def;
                }
            }
        }
        return null;
    }
}
