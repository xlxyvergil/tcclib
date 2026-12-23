package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

import com.xlxyvergil.tcclib.client.fx.api.FxBeamSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxBurst;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxForceMode;
import com.xlxyvergil.tcclib.client.fx.api.FxMotion;
import com.xlxyvergil.tcclib.client.fx.api.FxNoise;
import com.xlxyvergil.tcclib.client.fx.api.FxNumber;
import com.xlxyvergil.tcclib.client.fx.api.FxOrbital;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleBirth;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleEmitter;
import com.xlxyvergil.tcclib.client.fx.api.FxPhysics;
import com.xlxyvergil.tcclib.client.fx.api.FxSimulationSpace;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailLifetime;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailWidthBasis;
import com.xlxyvergil.tcclib.client.fx.api.FxTransform;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Fail-fast configuration validation. Anything the profile does not define and the kernel cannot
 * compute without guessing is rejected here with an explicit exception instead of being silently
 * ignored or mapped onto a default behaviour.
 */
final class FxDefinitionValidator {

    private FxDefinitionValidator() {
    }

    static void validate(FxKernelProfile profile, FxEffectDefinition definition) {
        Set<String> ids = new HashSet<>();
        for (FxParticleEmitter e : definition.particleEmitters()) {
            if (!ids.add(e.id())) throw new IllegalArgumentException("duplicate component id '" + e.id() + "' in " + definition.id());
            if (!e.enabled()) continue;
            validateEmitter(profile, definition, e);
        }
        for (FxBeamSpec b : definition.beams()) {
            if (!ids.add(b.id())) throw new IllegalArgumentException("duplicate component id '" + b.id() + "' in " + definition.id());
            if (!b.enabled()) continue;
            validateBeam(profile, definition, b);
        }
    }

    private static void validateTransform(FxTransform tr, String where) {
        if (Math.abs(tr.scale().x()) < 1.0e-9f || Math.abs(tr.scale().y()) < 1.0e-9f || Math.abs(tr.scale().z()) < 1.0e-9f) {
            throw new IllegalArgumentException(where + ": singular transform scale " + tr.scale());
        }
        if (!finite(tr.translation().x()) || !finite(tr.translation().y()) || !finite(tr.translation().z())
                || !finite(tr.scale().x()) || !finite(tr.scale().y()) || !finite(tr.scale().z())
                || !finite(tr.rotation().x()) || !finite(tr.rotation().y()) || !finite(tr.rotation().z()) || !finite(tr.rotation().w())) {
            throw new IllegalArgumentException(where + ": non-finite transform");
        }
    }

    private static boolean finite(float v) {
        return !Float.isNaN(v) && !Float.isInfinite(v);
    }

    private static void requireConstantString(String value, String where, String label) {
        if (value != null && value.contains("\u0000")) throw new IllegalArgumentException(where + ": invalid " + label);
    }

    private static void validateEmitter(FxKernelProfile profile, FxEffectDefinition def, FxParticleEmitter e) {
        String where = def.id() + "/" + e.id();
        validateTransform(e.transform(), where);
        FxKernelProfile.Timing timing = profile.requireTiming(e.emission().timingProfile());
        if (e.emission().maxParticles() < 0) throw new IllegalArgumentException(where + ": maxParticles must be >= 0");
        if (e.emission().startDelayTicks() < 0) throw new IllegalArgumentException(where + ": startDelayTicks must be >= 0");
        Optional<FxBurst> burst = e.emission().burst();
        if (burst.isPresent()) {
            if (!(burst.get().intervalTicks() instanceof FxNumber.Constant)) {
                throw new UnsupportedOperationException(where + ": non-constant burst.intervalTicks is UNVERIFIED/unsupported");
            }
            float interval = ((FxNumber.Constant) burst.get().intervalTicks()).value();
            if (!(interval > 0f)) throw new IllegalArgumentException(where + ": burst.intervalTicks must be positive: " + interval);
        }
        FxParticleBirth birth = e.birth();
        if (!birth.positionShape().equals(birth.directionShape())) {
            throw new UnsupportedOperationException(where + ": separate positionShape/directionShape is UNVERIFIED/unsupported; only the single legacy shape sample is calibrated");
        }
        FxShapeMath.validateDistribution(profile, birth.positionShape(), where + " positionShape");
        if (!finite(birth.startRotation())) throw new IllegalArgumentException(where + ": non-finite startRotation");
        FxMotion motion = e.motion();
        if (motion.orbital().isPresent()) {
            FxOrbital orbital = motion.orbital().get();
            if (orbital.radialVelocity().isPresent()) {
                FxNumber rv = orbital.radialVelocity().get();
                boolean zero = rv instanceof FxNumber.Constant && ((FxNumber.Constant) rv).value() == 0f;
                if (!zero) throw new UnsupportedOperationException(where + ": non-zero orbital radialVelocity is UNVERIFIED/unsupported");
            }
            if (orbital.space().isPresent() && orbital.space().get() != FxSimulationSpace.LOCAL) {
                throw new UnsupportedOperationException(where + ": orbital space " + orbital.space().get() + " is UNVERIFIED/unsupported (only LOCAL angular motion is calibrated)");
            }
        }
        if (motion.forceMode().isPresent()) {
            if (profile.isLegacy()) {
                throw new IllegalArgumentException(where + ": forceMode is not part of the 1.20.1 force format (must be Optional.empty())");
            }
            if (motion.forceMode().get() != FxForceMode.ACCELERATION) {
                throw new UnsupportedOperationException(where + ": unknown force mode " + motion.forceMode().get());
            }
            // Optional.empty() on modern uses the the runtime's default mode (Acceleration)
            // MODERN ACCELERATION integrates dv = getForce() * (0.05 * dt) into the stored velocity after the move
        }
        if (motion.forceRandomized()) {
            throw new UnsupportedOperationException(where + ": forceRandomized=true is UNVERIFIED/unsupported");
        }
        if (motion.physics().isPresent()) {
            FxPhysics physics = motion.physics().get();
            if (!physics.enabled()) throw new IllegalArgumentException(where + ": FxMotion.physics present with enabled=false");
            if (physics.hasCollision()) throw new UnsupportedOperationException(where + ": physics collision is UNVERIFIED/unsupported");
        }
        if (motion.noise().isPresent()) {
            FxNoise noise = motion.noise().get();
            if (profile.isLegacy()) {
                if (noise.legacy().isPresent()) {
                    throw new IllegalArgumentException(where + ": 1.20.1 NoiseSetting has no legacy flag; Optional must be empty");
                }
            } else {
                if (!noise.legacy().isPresent() || !noise.legacy().get()) {
                    throw new UnsupportedOperationException(where + ": modern non-legacy field noise is UNVERIFIED/unsupported (only the legacy=true stamp is calibrated)");
                }
            }
        }
        if (e.trail().isPresent()) {
            FxTrailSpec trail = e.trail().get();
            if (trail.widthBasis() == FxTrailWidthBasis.WORLD_FULL_WIDTH || trail.widthBasis() == FxTrailWidthBasis.PARTICLE_SIZE_FACTOR) {
                throw new UnsupportedOperationException(where + ": trail widthBasis " + trail.widthBasis() + " is UNVERIFIED/unsupported (calibrated: VERSION_PROFILE/WORLD_HALF_WIDTH)");
            }
            if (Float.isNaN(trail.ratio()) || Float.isNaN(trail.minVertexDistance())) {
                throw new IllegalArgumentException(where + ": trial ratio/minVertexDistance must not be NaN");
            }
            FxTrailLifetime lifetime = trail.lifetime();
            if (lifetime instanceof FxTrailLifetime.FractionOfParticleLife && !Float.isFinite(trail.minVertexDistance())) {
                throw new IllegalArgumentException(where + ": minVertexDistance must be finite");
            }
        }
        if (!e.material().profileId().isEmpty() && e.material().profileId().contains("\u0000")) {
            throw new IllegalArgumentException(where + ": invalid material profileId");
        }
        requireConstantString(timing.name(), where, "timing");
    }

    private static void validateBeam(FxKernelProfile profile, FxEffectDefinition def, FxBeamSpec b) {
        String where = def.id() + "/" + b.id();
        if (!(b.durationBase() instanceof FxNumber.Constant)) {
            // non-constant durationBase cannot define a stable period without a profile; keep explicit
            throw new UnsupportedOperationException(where + ": non-constant beam durationBase is UNVERIFIED/unsupported");
        }
        if (((FxNumber.Constant) b.durationBase()).value() <= 0f) {
            throw new IllegalArgumentException(where + ": beam durationBase must be positive");
        }
    }
}
