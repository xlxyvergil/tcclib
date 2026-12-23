package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable authored effect definition: shared by every runtime instance and never mutated by
 * simulation or rendering. Components are independent so an instance can start, renew, emit once,
 * stop with residual fade, or hard-discard one emitter/beam without destroying siblings.
 *
 * @param id namespaced effect id
 * @param seed base seed for deterministic, instance-isolated random streams
 * @param bloomProfile version-appropriate Bloom control model and raw parameters
 * @param particleEmitters particle components in authored order
 * @param beams beam components in authored order
 * @param parameters named raw authored/extracted scalars retained for migration and diagnostics;
 *                   the kernel consumes typed module fields above and must not silently ignore keys
 */
public record FxEffectDefinition(FxEffectId id, long seed, FxBloomProfile bloomProfile,
                                 List<FxParticleEmitter> particleEmitters, List<FxBeamSpec> beams,
                                 Map<String, FxNumber> parameters) {

    public FxEffectDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(bloomProfile, "bloomProfile");
        Objects.requireNonNull(particleEmitters, "particleEmitters");
        Objects.requireNonNull(beams, "beams");
        Objects.requireNonNull(parameters, "parameters");
        particleEmitters = List.copyOf(particleEmitters);
        beams = List.copyOf(beams);
        parameters = Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }
}
