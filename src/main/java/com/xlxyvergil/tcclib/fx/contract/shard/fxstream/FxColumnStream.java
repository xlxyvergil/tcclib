package com.xlxyvergil.tcclib.fx.contract.shard.fxstream;

import com.xlxyvergil.tcclib.client.fx.api.FxAlphaStop;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomBinding;
import com.xlxyvergil.tcclib.client.fx.api.FxColor;
import com.xlxyvergil.tcclib.client.fx.api.FxColorGradient;
import com.xlxyvergil.tcclib.client.fx.api.FxColorSource;
import com.xlxyvergil.tcclib.client.fx.api.FxEmission;
import com.xlxyvergil.tcclib.client.fx.api.FxMaterial;
import com.xlxyvergil.tcclib.client.fx.api.FxMotion;
import com.xlxyvergil.tcclib.client.fx.api.FxNumber;
import com.xlxyvergil.tcclib.client.fx.api.FxOrbital;
import com.xlxyvergil.tcclib.client.fx.api.FxOrbitalMode;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleBirth;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleEmitter;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleOverLifetime;
import com.xlxyvergil.tcclib.client.fx.api.FxQuat;
import com.xlxyvergil.tcclib.client.fx.api.FxRadialDistribution;
import com.xlxyvergil.tcclib.client.fx.api.FxRgbStop;
import com.xlxyvergil.tcclib.client.fx.api.FxSimulationSpace;
import com.xlxyvergil.tcclib.client.fx.api.FxSpawnShape;
import com.xlxyvergil.tcclib.client.fx.api.FxSpawnShapeSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxTransform;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;
import com.xlxyvergil.tcclib.client.fx.api.FxVector;
import com.xlxyvergil.tcclib.fx.contract.shard.fxkernel.FxKernelProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Reusable, pure-Java "column source to target" continuous particle stream factory (self-developed
 * visual language, both Minecraft lines). It is deliberately independent of any host, block or
 * effect name: the caller supplies, per column, a named runtime anchor and the world/host-frame
 * vector from that anchor to its target, plus the travel time, emission budget, particle size,
 * colour ramp, material and Bloom binding. Nothing about the workbench length, elevation, corner
 * count, rate, cap or colour is hard-coded here, so the altar slice can drive the same builder
 * from its own pillar geometry and scale while keeping its original ritual windows.
 *
 * <p>How one column works (real kernel semantics, no new kernel code):</p>
 * <ul>
 *   <li>one {@link FxParticleEmitter} in WORLD simulation space anchored at the existing source
 *       anchor; its rotation is the shortest-arc unit quaternion taking local +Y to the caller's
 *       source-to-target direction (so elevation and length come only from that vector);</li>
 *   <li>a CONE birth shape whose base disk (radius {@code spawnRadius}, perpendicular to the
 *       travel axis) is the birth position and whose initial direction is +Y with only a tiny
 *       authored angle; the birth speed is {@code birthSpeed} in raw units;</li>
 *   <li>velocityOverLifetime.linear along local +Y is solved here as
 *       {@code travel / (0.05 * lifetimeTicks) - birthSpeed} so the constant per-tick axial speed
 *       (stored birth velocity + 0.05*linear) is exactly {@code travel / lifetimeTicks}: the
 *       oldest sample has travelled the full anchor-to-target length when its lifetime fades to
 *       zero. The orbital module is present with zero orbital velocity (the verified way the
 *       kernel applies the linear term) and speedModifier 1;</li>
 *   <li>no noise, no force, no physics, and deliberately NO trail/ribbon: the visible stream is
 *       only the overlap of small additive soft-glow sprites, so stopping a stream cannot leave
 *       a dangling ribbon behind. Colour and alpha come from the caller's two-plane lifetime
 *       gradient (white opaque birth colour multiplied by it); size stays constant.</li>
 * </ul>
 *
 * <p>Lifecycle and capacity: each emitter is a bounded looping emitter ({@code maxParticlesPerColumn}
 * hard per-column cap, no burst, no start delay, duration {@code durationTicks}). A steady-state
 * request is {@code ratePerTick * lifetimeTicks} live particles per column, which the spec
 * requires to fit inside the cap, so a correctly sized stream does not silently reject spawns.
 * Ambient/ACTIVE replacement, residual fade (particles keep travelling and fade over their
 * remaining lifetime) and HARD discard (removal / chunk unload / world switch) stay owned by the
 * shared {@code FxClientService}/{@code FxClientModule}/{@code FxKernelRuntime}; this class never
 * creates instances, runs ticks or removes anything. Multiple instances are independent because
 * every host gets its own kernel instance built from the same immutable definition.</p>
 */
public final class FxColumnStream {

    /** Kernel-documented velocity unit factor: raw velocityOverLifetime.linear contributes 0.05 per tick. */
    public static final float LINEAR_VELOCITY_FACTOR = 0.05f;
    /** Time in ticks of one linear velocity step; the kernel advances one client tick per update. */
    public static final float TICKS_PER_STEP = 1.0f;

    private static final FxVec3 ONE = new FxVec3(1f, 1f, 1f);
    private static final FxVec3 ZERO_POS = new FxVec3(0f, 0f, 0f);
    private static final FxVector ZERO_VEC = new FxVector(c(0f), c(0f), c(0f));
    private static final FxVec3 UP = new FxVec3(0f, 1f, 0f);
    private static final FxColor WHITE = new FxColor(1f, 1f, 1f, 1f);

    private FxColumnStream() {
    }

    /**
     * One source column: the existing runtime anchor name plus the vector from that anchor to the
     * target. The vector is in world axes (the emitter is WORLD space at {@code anchor}); its
     * magnitude is the nominal travel length and its Y component sets the elevation. The target
     * is nominal: the emitter is rotation-anchored, not a moving-target tracker, so callers with
     * a bobbing/loose target should aim at its nominal centre (the workbench core bobs only
     * +-0.045 blocks around the authored centre).
     */
    public record Column(String anchor, float dx, float dy, float dz) {
        public Column {
            Objects.requireNonNull(anchor, "anchor");
            if (anchor.isBlank()) throw new IllegalArgumentException("column anchor must not be blank");
            if (!finite(dx) || !finite(dy) || !finite(dz)) throw new IllegalArgumentException("column direction must be finite");
            if (lengthOf(dx, dy, dz) < 1.0e-4f) throw new IllegalArgumentException("column direction must be non-zero");
        }

        public float length() {
            return lengthOf(dx, dy, dz);
        }

        /** Elevation of the source-to-target vector in degrees above horizontal (-90..90). */
        public float elevationDegrees() {
            return (float) Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        }
    }

    /**
     * Fully explicit stream preset. Every value is authored by the caller; no field is derived
     * from a specific workbench/altar constant. The compact constructor rejects configurations
     * that cannot be a stable bounded stream.
     *
     * @param emitterIdPrefix   component id prefix; column i is {@code prefix + i}
     * @param columns           source-anchored columns (at least one)
     * @param lifetimeTicks     constant particle travel time in client ticks (also the fade-out tail)
     * @param ratePerTick       constant raw emission rate per column per tick
     * @param maxParticlesPerColumn hard kernel pool cap for one column emitter
     * @param particleHalfSize  additive soft-glow sprite half extent in blocks
     * @param spawnRadius       birth-disk radius around the source anchor in blocks
     * @param coneAngleDegrees  authored CONE angle in degrees (FxSpawnShapeSpec uses degrees); keep tiny for a column
     * @param birthSpeed        raw birth speed scalar along the cone direction
     * @param durationTicks     authored looping emitter duration with no burst and no start delay
     * @param colorStops        lifetime RGB ramp (white opaque birth colour * ramp)
     * @param alphaStops        lifetime alpha plane (0 at birth/fade-out ends)
     * @param material          additive soft-glow material (own asset, depth test on, depth write off)
     * @param bloom             per-layer Bloom binding; enabled bindings are the only layers feeding the shared emission mask
     */
    public record Spec(String emitterIdPrefix, List<Column> columns, float lifetimeTicks, float ratePerTick,
                       int maxParticlesPerColumn, float particleHalfSize, float spawnRadius, float coneAngleDegrees,
                       float birthSpeed, int durationTicks, List<FxRgbStop> colorStops, List<FxAlphaStop> alphaStops,
                       FxMaterial material, FxBloomBinding bloom) {

        public Spec {
            Objects.requireNonNull(emitterIdPrefix, "emitterIdPrefix");
            if (emitterIdPrefix.isBlank()) throw new IllegalArgumentException("emitterIdPrefix must not be blank");
            Objects.requireNonNull(columns, "columns");
            columns = List.copyOf(columns);
            if (columns.isEmpty()) throw new IllegalArgumentException("at least one column is required");
            if (!(lifetimeTicks > 0f) || !finite(lifetimeTicks)) throw new IllegalArgumentException("lifetimeTicks must be positive");
            if (!(ratePerTick > 0f) || !finite(ratePerTick)) throw new IllegalArgumentException("ratePerTick must be positive");
            if (maxParticlesPerColumn <= 0) throw new IllegalArgumentException("maxParticlesPerColumn must be positive");
            if (!(particleHalfSize > 0f) || !finite(particleHalfSize)) throw new IllegalArgumentException("particleHalfSize must be positive");
            if (!(spawnRadius >= 0f) || !finite(spawnRadius)) throw new IllegalArgumentException("spawnRadius must be finite and non-negative");
            if (!(coneAngleDegrees >= 0f) || !finite(coneAngleDegrees)) throw new IllegalArgumentException("coneAngleDegrees must be finite and non-negative");
            if (!(birthSpeed >= 0f) || !finite(birthSpeed)) throw new IllegalArgumentException("birthSpeed must be finite and non-negative");
            if (durationTicks <= 0) throw new IllegalArgumentException("durationTicks must be positive");
            Objects.requireNonNull(colorStops, "colorStops");
            Objects.requireNonNull(alphaStops, "alphaStops");
            colorStops = List.copyOf(colorStops);
            alphaStops = List.copyOf(alphaStops);
            if (colorStops.isEmpty() || alphaStops.isEmpty()) throw new IllegalArgumentException("both colour planes need at least one stop");
            Objects.requireNonNull(material, "material");
            Objects.requireNonNull(bloom, "bloom");
            int required = (int) Math.ceil(ratePerTick * lifetimeTicks - 1.0e-4d);
            if (maxParticlesPerColumn < required) {
                throw new IllegalArgumentException("maxParticlesPerColumn " + maxParticlesPerColumn + " cannot hold the steady-state live request " + required + " (" + ratePerTick + "/tick * " + lifetimeTicks + " ticks)");
            }
            float birthAxial = birthSpeed * LINEAR_VELOCITY_FACTOR;
            for (Column column : columns) {
                float speed = column.length() / lifetimeTicks;
                if (!(speed > birthAxial + 1.0e-6f)) {
                    throw new IllegalArgumentException("column " + column.anchor() + ": travel " + column.length() + "/" + lifetimeTicks + " ticks must exceed the raw birth speed contribution " + birthAxial);
                }
            }
        }

        /** Hard declared particle budget for this effect: columns x per-column cap (at any instant, ignoring global limits). */
        public int totalParticleBudget() {
            return columns.size() * maxParticlesPerColumn;
        }

        /** Steady-state requested live particles per column = rate x lifetime (verified to fit the cap). */
        public float steadyStateLivePerColumn() {
            return ratePerTick * lifetimeTicks;
        }

        /** Steady-state requested live particles for all columns; must be <= {@link #totalParticleBudget()}. */
        public float steadyStateLiveTotal() {
            return steadyStateLivePerColumn() * columns.size();
        }

        /** Spare headroom per column between the steady-state live request and the hard cap. */
        public float headroomPerColumn() {
            return maxParticlesPerColumn - steadyStateLivePerColumn();
        }
    }

    /**
     * Builds the immutable bounded emitters of one stream effect for the given kernel profile.
     * Pure factory: no runtime, tick, scene or GL side effect. The returned list can be placed
     * directly into an {@code FxEffectDefinition} of the shared service.
     */
    public static List<FxParticleEmitter> emitters(FxKernelProfile profile, Spec spec) {
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(spec, "spec");
        FxColorGradient lifetime = new FxColorGradient(spec.colorStops(), spec.alphaStops());
        List<FxParticleEmitter> out = new ArrayList<>(spec.columns().size());
        for (int i = 0; i < spec.columns().size(); i++) {
            Column column = spec.columns().get(i);
            float len = column.length();
            float dx = column.dx() / len;
            float dy = column.dy() / len;
            float dz = column.dz() / len;
            // Constant axial speed = travel/lifetime per tick. Stored birth velocity contributes birthSpeed*0.05;
            // the linear velocity-over-lifetime term supplies the rest in local +Y (kernel multiplies by 0.05).
            float linearValue = linearVelocityValue(spec, column);
            FxSpawnShapeSpec cone = new FxSpawnShapeSpec(FxSpawnShape.CONE, spec.spawnRadius(), spec.coneAngleDegrees(),
                    UP, FxRadialDistribution.VERSION_PROFILE, 1.0f);
            FxParticleBirth birth = new FxParticleBirth(cone, cone, c(spec.lifetimeTicks()), c(spec.birthSpeed()),
                    c(spec.particleHalfSize()), new FxColorSource.Solid(WHITE), 0f, ZERO_POS);
            FxEmission emission = new FxEmission(profile.exactTimingProfileId(), c(spec.ratePerTick()), Optional.empty(),
                    spec.maxParticlesPerColumn(), 0, spec.durationTicks(), true);
            FxParticleOverLifetime over = new FxParticleOverLifetime(c(1.0f), new FxColorSource.Gradient(lifetime), c(0f));
            FxOrbital orbital = new FxOrbital(FxOrbitalMode.ANGULAR_VELOCITY, ZERO_VEC, ZERO_VEC, c(1f), Optional.empty(), Optional.of(FxSimulationSpace.LOCAL));
            FxMotion motion = new FxMotion(new FxVector(c(0f), c(linearValue), c(0f)), Optional.of(orbital), Optional.empty(),
                    FxSimulationSpace.LOCAL, Optional.empty(), false, Optional.empty(), Optional.empty());
            FxTransform transform = new FxTransform(ZERO_POS, axisToY(dx, dy, dz), ONE);
            out.add(new FxParticleEmitter(spec.emitterIdPrefix() + i, true, FxSimulationSpace.WORLD,
                    Optional.of(column.anchor()), transform, emission, birth, over, motion, Optional.empty(), spec.material(), spec.bloom()));
        }
        return List.copyOf(out);
    }

    /** Linear raw velocityOverLifetime.y for a SPEC (exposed for callers that declare parameters/diagnostics). */
    public static float linearVelocityValue(Spec spec, Column column) {
        return column.length() / (LINEAR_VELOCITY_FACTOR * spec.lifetimeTicks() * TICKS_PER_STEP) - spec.birthSpeed();
    }

    /** Shortest-arc unit quaternion taking local +Y to the unit direction (dx,dy,dz). */
    public static FxQuat axisToY(float dx, float dy, float dz) {
        if (dy > 1.0f - 1.0e-6f) return FxQuat.IDENTITY;
        if (dy < -1.0f + 1.0e-6f) return new FxQuat(1f, 0f, 0f, 0f);
        // cross((0,1,0), D) = (dz, 0, -dx); FxXform.rotate normalises the quaternion.
        return new FxQuat(dz, 0f, -dx, 1f + dy);
    }

    private static float lengthOf(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    private static boolean finite(float v) {
        return !Float.isNaN(v) && !Float.isInfinite(v);
    }

    private static FxNumber c(float value) {
        return new FxNumber.Constant(value);
    }
}
