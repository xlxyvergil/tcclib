package com.xlxyvergil.tcclib.fx.contract.shard.fxworkbench;

import com.xlxyvergil.tcclib.client.fx.api.FxAlphaStop;
import com.xlxyvergil.tcclib.client.fx.api.FxAssetId;
import com.xlxyvergil.tcclib.client.fx.api.FxBlendMode;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomBinding;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomChannel;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomControl;
import com.xlxyvergil.tcclib.client.fx.api.FxBloomProfile;
import com.xlxyvergil.tcclib.client.fx.api.FxBurst;
import com.xlxyvergil.tcclib.client.fx.api.FxColor;
import com.xlxyvergil.tcclib.client.fx.api.FxColorGradient;
import com.xlxyvergil.tcclib.client.fx.api.FxColorSource;
import com.xlxyvergil.tcclib.client.fx.api.FxCurve;
import com.xlxyvergil.tcclib.client.fx.api.FxCubicSegment;
import com.xlxyvergil.tcclib.client.fx.api.FxDisplayPlane;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectDefinition;
import com.xlxyvergil.tcclib.client.fx.api.FxEffectId;
import com.xlxyvergil.tcclib.client.fx.api.FxEmission;
import com.xlxyvergil.tcclib.client.fx.api.FxMaterial;
import com.xlxyvergil.tcclib.client.fx.api.FxMotion;
import com.xlxyvergil.tcclib.client.fx.api.FxNoise;
import com.xlxyvergil.tcclib.client.fx.api.FxNoiseQuality;
import com.xlxyvergil.tcclib.client.fx.api.FxNumber;
import com.xlxyvergil.tcclib.client.fx.api.FxOrbital;
import com.xlxyvergil.tcclib.client.fx.api.FxOrbitalMode;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleBirth;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleEmitter;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleOverLifetime;
import com.xlxyvergil.tcclib.client.fx.api.FxQuat;
import com.xlxyvergil.tcclib.client.fx.api.FxRadialDistribution;
import com.xlxyvergil.tcclib.client.fx.api.FxRandomBinding;
import com.xlxyvergil.tcclib.client.fx.api.FxRgbStop;
import com.xlxyvergil.tcclib.client.fx.api.FxSimulationSpace;
import com.xlxyvergil.tcclib.client.fx.api.FxSpawnShape;
import com.xlxyvergil.tcclib.client.fx.api.FxSpawnShapeSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxTextureFilter;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailLifetime;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailUvMode;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailWidthBasis;
import com.xlxyvergil.tcclib.client.fx.api.FxTransform;
import com.xlxyvergil.tcclib.client.fx.api.FxVec2;
import com.xlxyvergil.tcclib.client.fx.api.FxVec3;
import com.xlxyvergil.tcclib.client.fx.api.FxVector;
import com.xlxyvergil.tcclib.fx.contract.shard.fxkernel.FxKernelProfile;
import com.xlxyvergil.tcclib.fx.contract.shard.fxstream.FxColumnStream;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Immutable self-developed workbench FX definitions (5 effects, both MC lines).
 *
 * <p>Visual direction (user decision, supersedes the earlier Photon-equivalence goal for the
 * workbench corner effects): the four corner-top-to-floating-core connections of BOTH workbenches
 * are the same self-developed thick, dense, clearly readable continuous particle streams. The two
 * Teshin effects and the two Riven effects keep their existing effect ids/seeds and controller
 * timing but are now all produced by the shared {@link FxColumnStream} factory: Teshin is a cool
 * cyan-blue ambient stream; Riven is a warm-red ambient stream and a denser, thicker, brighter
 * ACTIVE stream that replaces it. There is no per-workbench stream experiment switch and no
 * old-beam fallback table. The Riven central twin-column ({@code riven_pillar}, ACTIVE only) is now
 * built from the same {@link FxColumnStream} too: two nested single-column streams from the live
 * pillar base straight up to the nominal floating-core centre, an outer wide dim oxblood sheath and
 * an inner tighter brighter scarlet core. {@code teshin_spark} and the Riven spiral
 * ({@code kuva_spiral}) are deliberately left exactly as authored: they are not streams and are not
 * replaced.</p>
 *
 * <p>The remaining authored values below were transcribed from the corresponding version's own
 * {@code client.fx.LibFxAssets} generator (the source that authored the .fx resources), with the
 * per-version differences kept explicit:</p>
 * <ul>
 *   <li>Legacy 1.20.1: per-emitter/per-trail Bloom switch + tint (PER_EMITTER profile); the Riven
 *       spiral still has Bloom off; the two central stream layers have their own enabled legacy
 *       channels/tints (deep oxblood outer, hot crimson core); noise has no legacy flag (Optional.empty).</li>
 *   <li>Modern 1.21.1: Bloom is one shared post-process (GLOBAL_POST profile, single channel).
 *       Per-layer bindings stay untinted (the channel tint is applied once in the final composite),
 *       but the authored per-layer switch still gates whether a layer feeds the independent
 *       emissive mask: only enabled bindings emit into it, so the Riven spiral body and spiral trail
 *       never bloom while the corner streams, central twin-column streams and Teshin spark stay enabled.
 *       Spark noise is stamped legacy=true (authored {@code cfg.noise.setLegacy(true)});
 *       RandomConstant has no decimals flag (Optional.empty continuous).</li>
 * </ul>
 *
 * <p>Values NOT authored in LibFxAssets (Bloom strength/threshold/knee/radius/exposure/mips/hdr,
 * random-gradient owner binding/salt, trail ratio*life override behaviour) are
 * CANDIDATE calibration inputs. They are isolated in {@link #bloomProfile(FxKernelProfile)} and the
 * trail/color helpers so C3/D calibration can replace them without touching the authored table.
 * This class is UNWIRED by default (see client.fx.WorkbenchFxEffects dev selection).</p>
 */
public final class FxWorkbenchDefinitions {

    public static final String NAMESPACE = "tcclib";
    public static final String TESHIN_BEAM = "teshin_beam";
    public static final String TESHIN_SPARK = "teshin_spark";
    public static final String RIVEN_BEAM = "riven_beam";
    public static final String RIVEN_BEAM_ACTIVE = "riven_beam_active";
    public static final String RIVEN_PILLAR = "riven_pillar";

    /** Authored geometry constants (WorkbenchCoreMath; duplicated here as data, the facade binds the live values). */
    public static final float CENTER_Y = 1.45f;
    public static final float PILLAR_BASE_Y = 0.75f;
    public static final float SOURCE_Y = 0.75f;
    public static final float SOURCE_OFFSET = 0.34375f;

    public static final String ANCHOR_CORE = "core";
    public static final String ANCHOR_PILLAR_BASE = "pillar_base";
    public static final String SOURCE_ANCHOR_PREFIX = "source_";
    public static final int BEAM_COUNT = 4;

    // ------------------------------------------------------------------ shared corner-stream parameters (authored, self-developed)
    // The reusable geometry/speed/budget/lifecycle logic lives in FxColumnStream; only the workbench's
    // own theme, density and geometry bindings are authored here. The column length/elevation are
    // derived from the existing corner-top anchors and the nominal floating-core centre (CENTER_Y);
    // FxColumnStream itself hard-codes none of them.
    /** Constant travel time in client ticks from a corner top to the floating core (also the residual fade tail). */
    private static final float STREAM_LIFE_TICKS = 18f;
    /** Raw birth speed scalar along the tiny cone; the linear term is solved by FxColumnStream from travel/life. */
    private static final float STREAM_BIRTH_SPEED = 0.6f;
    /** Authored CONE angle in degrees (FxSpawnShapeSpec uses degrees): essentially parallel collimated columns. */
    private static final float STREAM_CONE_ANGLE_DEGREES = 0.07f;
    /** Authored looping emitter duration in ticks (no burst, no start delay). */
    private static final int STREAM_DURATION_TICKS = 240;
    /** Per-column hard particle caps: 7/tick x 18 = 126 live ambient, 9/tick x 18 = 162 live ACTIVE, both with headroom. */
    private static final int STREAM_MAX_AMBIENT = 144;
    private static final int STREAM_MAX_ACTIVE = 192;
    // Teshin ambient: cool cyan-blue, same thick dense columns as Riven ambient but slightly slimmer (old width ratio .07 vs .13).
    private static final float TESHIN_STREAM_RATE = 7.0f;
    private static final float TESHIN_STREAM_HALF_SIZE = 0.036f;
    private static final float TESHIN_STREAM_SPAWN_RADIUS = 0.022f;
    // Riven ambient: warm red reference stream kept exactly at the calibrated trial values.
    private static final float RIVEN_STREAM_RATE = 7.0f;
    private static final float RIVEN_STREAM_HALF_SIZE = 0.038f;
    private static final float RIVEN_STREAM_SPAWN_RADIUS = 0.024f;
    // Riven ACTIVE boost: denser, thicker and wider-born warm-red stream replacing the ambient one.
    private static final float RIVEN_ACTIVE_RATE = 9.0f;
    private static final float RIVEN_ACTIVE_HALF_SIZE = 0.044f;
    private static final float RIVEN_ACTIVE_SPAWN_RADIUS = 0.028f;

    // ------------------------------------------------------------------ Riven central twin-column streams (ACTIVE only)
    // Both former central beams are replaced by the same FxColumnStream factory: two nested single-column
    // streams from the live pillar_base anchor straight up to the nominal floating-core centre (rise 0.7).
    // The outer sheath is wide, sparse and dim (deep oxblood); the inner core is tight, brighter and hotter
    // (scarlet). Rates and half extents are deliberately kept low relative to the corner streams: additive
    // sprites overlap densely on a short vertical column, so a naive copy of the corner energy would clip
    // all three channels and turn the centre white. These values keep the estimated on-axis additive sum
    // red-dominant even where the two layers peak together (design estimate, not a measured frame).
    // 1.5/tick is deliberate: both timing profiles realise it identically (legacy exact emits 2 on every other age).
    private static final float PILLAR_OUTER_RATE = 1.5f;
    private static final int PILLAR_OUTER_MAX = 36;
    private static final float PILLAR_OUTER_HALF_SIZE = 0.088f;
    private static final float PILLAR_OUTER_SPAWN_RADIUS = 0.014f;
    private static final float PILLAR_INNER_RATE = 2.0f;
    private static final int PILLAR_INNER_MAX = 44;
    private static final float PILLAR_INNER_HALF_SIZE = 0.038f;
    private static final float PILLAR_INNER_SPAWN_RADIUS = 0.006f;
    private static final String PILLAR_OUTER_EMITTER_PREFIX = "kuva_pillar_";
    private static final String PILLAR_INNER_EMITTER_PREFIX = "kuva_pillar_core_";
    private static final String PILLAR_OUTER_LEGACY_CHANNEL = "tcclib_riven_pillar_outer_stream";
    private static final String PILLAR_INNER_LEGACY_CHANNEL = "tcclib_riven_pillar_core_stream";

    // authored ARGB theme colours (spark / pillar themes, and the legacy per-emitter Bloom tints)
    private static final int T_BLUE = 0xFF7FC4FF;
    private static final int T_PALE = 0xFFBFE0FF;
    private static final int T_GOLD = 0xFFFFD27A;
    private static final int T_WHITE = 0xFFFFF3D6;
    private static final int BLOOM_T = 0xFFBFE0FF;
    private static final int BLOOM_R = 0xFF8A141A;
    // Authored oxblood pillar theme: deep outer sheath tint (legacy) and hot core tint (legacy).
    private static final int K_DARK = 0xFF7A0F1C;
    private static final int K_CORE = 0xFFB02432;

    private static final FxAssetId OWN_GLOW = new FxAssetId("tcclib", "fx/glow_soft");
    /** C3b own procedural four-point spark sprite (8x8, binary alpha, analytic grayscale shading); used by Teshin spark + its trail only. */
    private static final FxAssetId OWN_SPARK_STAR = new FxAssetId("tcclib", "fx/spark_star");
    private static final FxAssetId OWN_SHADER = new FxAssetId("tcclib", "fx/builtin_world");

    private static final FxVec3 ONE = new FxVec3(1f, 1f, 1f);
    private static final FxVector ZERO_VEC = new FxVector(c(0f), c(0f), c(0f));
    private static final long SAL_ENABLED = 0x77C1B0A5D0EEL;

    private FxWorkbenchDefinitions() {
    }

    public static FxEffectId id(String name) {
        return new FxEffectId(NAMESPACE, name);
    }

    public static List<String> names() {
        return List.of(TESHIN_BEAM, TESHIN_SPARK, RIVEN_BEAM, RIVEN_BEAM_ACTIVE, RIVEN_PILLAR);
    }

    // ------------------------------------------------------------------ public factory

    /**
     * Builds the five immutable definitions for the given kernel profile (all sharing its global
     * Bloom profile). This is the only table: the two Teshin corner effects and the two Riven
     * corner effects are all continuous particle streams from the shared {@link FxColumnStream}
     * factory; there is no property/flag-selected alternative table.
     */
    public static List<FxEffectDefinition> definitions(FxKernelProfile profile) {
        FxBloomProfile bloom = bloomProfile(profile);
        List<FxEffectDefinition> out = new ArrayList<>(5);
        out.add(teshinCornerStream(profile, bloom));
        out.add(teshinSpark(profile, bloom));
        out.add(rivenCornerStream(profile, bloom, false));
        out.add(rivenCornerStream(profile, bloom, true));
        out.add(rivenPillar(profile, bloom));
        return Collections.unmodifiableList(out);
    }

    /**
     * The single global Bloom profile for one version. Legacy = PER_EMITTER; modern = GLOBAL_POST with
     * one enabled channel. Modern numeric parameters remain CANDIDATE placeholders.
     *
     * <p>C3b legacy calibration: the 1.20.1 PER_EMITTER numbers now come from the actual Photon
     * 1.1.17 jar (unreal_composite.json default BloomIntensive 1.7, BloomRadius set to 1.0, three
     * finished RGBA8 blur stages; see {@code FxLegacyBloomModel}). {@code strength=1.7},
     * {@code radius=1.0}, {@code mips=3}, {@code hdr=0} mirror those observed values. The generic
     * {@code threshold}/{@code softKnee}/{@code exposure} keys are not used by the legacy
     * per-emitter path (it has no bright-pass extraction); they stay neutral and are ignored by the
     * calibrated legacy branch. The modern 1.21.1 branch below is byte-for-byte unchanged.</p>
     */
    public static FxBloomProfile bloomProfile(FxKernelProfile profile) {
        if (profile.isLegacy()) {
            return new FxBloomProfile("tcclib-wb-1.20.1-per-emitter", FxBloomControl.PER_EMITTER, true, List.of(),
                    bloomParams(1.7f, 0.0f, 0.5f, 1.0f, 1.0f, 3f, 0f));
        }
        FxBloomChannel channel = new FxBloomChannel("tcclib_wb_global", true, new FxColor(1f, 1f, 1f, 1f),
                bloomParams(1.0f, 0.55f, 0.5f, 1.0f, 1.0f, 5f, 0f));
        return new FxBloomProfile("tcclib-wb-1.21.1-global-post", FxBloomControl.GLOBAL_POST, true, List.of(channel),
                bloomParams(1.0f, 0.55f, 0.5f, 1.0f, 1.0f, 5f, 0f));
    }

    private static Map<String, FxNumber> bloomParams(float strength, float threshold, float softKnee, float radius,
                                                     float exposure, float mips, float hdr) {
        Map<String, FxNumber> m = new LinkedHashMap<>();
        m.put("strength", c(strength));
        m.put("threshold", c(threshold));
        m.put("softKnee", c(softKnee));
        m.put("radius", c(radius));
        m.put("exposure", c(exposure));
        m.put("mips", c(mips));
        m.put("hdr", c(hdr));
        return Collections.unmodifiableMap(m);
    }

    // ------------------------------------------------------------------ 1/3/4: shared corner-top -> core particle streams (Teshin + Riven)

    private static FxEffectDefinition teshinCornerStream(FxKernelProfile p, FxBloomProfile bloom) {
        FxColumnStream.Spec spec = streamSpec(p, TESHIN_STREAM_RATE, STREAM_MAX_AMBIENT, TESHIN_STREAM_HALF_SIZE,
                TESHIN_STREAM_SPAWN_RADIUS, "tcclib_teshin_beam_stream", BLOOM_T, teshinStreamRamp(), streamAlpha());
        return streamDefinition(p, bloom, TESHIN_BEAM, 0x57454001L, spec);
    }

    private static FxEffectDefinition rivenCornerStream(FxKernelProfile p, FxBloomProfile bloom, boolean boost) {
        FxColumnStream.Spec spec;
        if (boost) {
            spec = streamSpec(p, RIVEN_ACTIVE_RATE, STREAM_MAX_ACTIVE, RIVEN_ACTIVE_HALF_SIZE,
                    RIVEN_ACTIVE_SPAWN_RADIUS, "tcclib_riven_beam_active_stream", BLOOM_R, rivenStreamRamp(), streamAlpha());
        } else {
            spec = streamSpec(p, RIVEN_STREAM_RATE, STREAM_MAX_AMBIENT, RIVEN_STREAM_HALF_SIZE,
                    RIVEN_STREAM_SPAWN_RADIUS, "tcclib_riven_beam_stream", BLOOM_R, rivenStreamRamp(), streamAlpha());
        }
        return streamDefinition(p, bloom, boost ? RIVEN_BEAM_ACTIVE : RIVEN_BEAM, boost ? 0x57454003L : 0x57454002L, spec);
    }

    /**
     * Workbench binding of the shared stream factory: four columns from the existing runtime corner
     * anchors {@code source_0..3} toward the nominal floating-core centre. The direction vector is
     * derived from the workbench's own authored geometry constants, never stored inside FxColumnStream.
     */
    private static FxColumnStream.Spec streamSpec(FxKernelProfile p, float ratePerTick, int maxParticlesPerColumn,
                                                  float halfSize, float spawnRadius, String legacyChannel, int legacyTint,
                                                  List<FxRgbStop> rgbStops, List<FxAlphaStop> alphaStops) {
        float dy = CENTER_Y - SOURCE_Y;
        List<FxColumnStream.Column> columns = new ArrayList<>(BEAM_COUNT);
        for (int k = 0; k < BEAM_COUNT; k++) {
            float sx = (k & 1) == 0 ? -SOURCE_OFFSET : SOURCE_OFFSET;
            float sz = (k & 2) == 0 ? -SOURCE_OFFSET : SOURCE_OFFSET;
            // source_k sits at (sx, SOURCE_Y, sz); the target is the nominal core centre above the block axis (0, CENTER_Y, 0).
            columns.add(new FxColumnStream.Column(SOURCE_ANCHOR_PREFIX + k, -sx, dy, -sz));
        }
        FxBloomBinding binding = layerBloom(p, true, legacyTint, legacyChannel);
        return new FxColumnStream.Spec("stream_", columns, STREAM_LIFE_TICKS, ratePerTick, maxParticlesPerColumn,
                halfSize, spawnRadius, STREAM_CONE_ANGLE_DEGREES, STREAM_BIRTH_SPEED, STREAM_DURATION_TICKS,
                rgbStops, alphaStops, streamMaterial(), binding);
    }

    private static FxEffectDefinition streamDefinition(FxKernelProfile p, FxBloomProfile bloom, String name, long seed, FxColumnStream.Spec spec) {
        List<FxParticleEmitter> emitters = FxColumnStream.emitters(p, spec);
        Map<String, FxNumber> params = new LinkedHashMap<>();
        putStreamParameters(params, "stream.", spec);
        return new FxEffectDefinition(id(name), seed, bloom, emitters, List.of(), Collections.unmodifiableMap(params));
    }

    /**
     * Echoes one FxColumnStream spec's authored geometry/budget values into the definition's diagnostic
     * parameter map (pure data for tests/diagnostics; the kernel never consumes these keys).
     */
    private static void putStreamParameters(Map<String, FxNumber> params, String prefix, FxColumnStream.Spec spec) {
        FxColumnStream.Column first = spec.columns().get(0);
        params.put(prefix + "columns", c(spec.columns().size()));
        params.put(prefix + "ratePerColumnPerTick", c(spec.ratePerTick()));
        params.put(prefix + "maxParticlesPerColumn", c(spec.maxParticlesPerColumn()));
        params.put(prefix + "totalParticleBudget", c(spec.totalParticleBudget()));
        params.put(prefix + "steadyStateLivePerColumn", c(spec.steadyStateLivePerColumn()));
        params.put(prefix + "headroomPerColumn", c(spec.headroomPerColumn()));
        params.put(prefix + "lifetimeTicks", c(spec.lifetimeTicks()));
        params.put(prefix + "birthSpeed", c(spec.birthSpeed()));
        params.put(prefix + "particleHalfSize", c(spec.particleHalfSize()));
        params.put(prefix + "spawnRadius", c(spec.spawnRadius()));
        params.put(prefix + "coneAngleDegrees", c(spec.coneAngleDegrees()));
        params.put(prefix + "durationTicks", c(spec.durationTicks()));
        params.put(prefix + "nominalTravelDistance", c(first.length()));
        params.put(prefix + "linearVelocityValue", c(FxColumnStream.linearVelocityValue(spec, first)));
        params.put(prefix + "elevationDegrees", c(first.elevationDegrees()));
    }

    /**
     * Riven warm-red mainstream ramp: bright warm peach-gold where the stream leaves the corner top,
     * saturated crimson along the shaft and deep red as it reaches the floating core. Additive overlap
     * gives the bright hot centre; the alpha plane fades in quickly, holds, then fades to zero at the core.
     */
    private static List<FxRgbStop> rivenStreamRamp() {
        return List.of(new FxRgbStop(0f, 1.00f, 0.66f, 0.50f),
                new FxRgbStop(0.22f, 1.00f, 0.30f, 0.24f),
                new FxRgbStop(0.65f, 0.96f, 0.14f, 0.15f),
                new FxRgbStop(1f, 0.72f, 0.06f, 0.10f));
    }

    /** Teshin cool cyan-blue ramp: ice-aqua at the corner top, vivid sky cyan along the shaft, azure to deep blue at the core. */
    private static List<FxRgbStop> teshinStreamRamp() {
        return List.of(new FxRgbStop(0f, 0.55f, 0.88f, 1.00f),
                new FxRgbStop(0.22f, 0.25f, 0.68f, 1.00f),
                new FxRgbStop(0.65f, 0.10f, 0.42f, 0.95f),
                new FxRgbStop(1f, 0.06f, 0.28f, 0.86f));
    }

    private static List<FxAlphaStop> streamAlpha() {
        return List.of(alpha(0f, 0f), alpha(0.10f, 0.85f), alpha(0.32f, 1f), alpha(0.72f, 0.90f), alpha(1f, 0f));
    }

    // ------------------------------------------------------------------ 2: teshin spark

    private static FxEffectDefinition teshinSpark(FxKernelProfile p, FxBloomProfile bloom) {
        boolean legacy = p.isLegacy();
        FxSpawnShapeSpec shape = new FxSpawnShapeSpec(FxSpawnShape.CIRCLE, 0.40f, 0f, new FxVec3(0f, 1f, 0f), FxRadialDistribution.VERSION_PROFILE, 0.30f);
        FxColorSource startColor = randomBetween(gradient(T_WHITE, T_GOLD), gradient(T_PALE, T_BLUE), FxRandomBinding.PARTICLE);
        FxParticleBirth birth = new FxParticleBirth(shape, shape,
                range(legacy, 6f, 10f, false), range(legacy, 0.2f, 0.5f, true), c(0.06f), startColor, 0f,
                new FxVec3(0f, CENTER_Y - 0.10f, 0f));
        FxEmission emission = new FxEmission(p.exactTimingProfileId(), c(1.6f), Optional.empty(), 90, 0, 160, true);
        // default Gradient(): white RGB start/end, then addAlpha appends to the default alpha plane
        FxColorGradient fade = new FxColorGradient(
                List.of(new FxRgbStop(0f, 1f, 1f, 1f), new FxRgbStop(1f, 1f, 1f, 1f)),
                List.of(alpha(0f, 1f), alpha(0f, 0f), alpha(0.2f, 0.85f), alpha(1f, 0f), alpha(1f, 1f)));
        FxParticleOverLifetime over = new FxParticleOverLifetime(
                new FxNumber.CurveValue(ecb(0f, 1f, 0f, 1f, 0.3f, 0.7f, 0.7f, 0.3f, 1f, 0f)),
                new FxColorSource.Gradient(fade), c(0f));
        FxOrbital orbital = new FxOrbital(FxOrbitalMode.ANGULAR_VELOCITY, new FxVector(c(0f), c(0.4f), c(0f)), ZERO_VEC, c(1f), Optional.empty(), Optional.empty());
        FxNoise noise = new FxNoise(FxNoiseQuality.NOISE_2D, legacy ? Optional.empty() : Optional.of(Boolean.TRUE),
                c(0.6f), new FxVector(c(0.06f), c(0.04f), c(0.06f)), c(0f), c(0f));
        FxMotion motion = new FxMotion(new FxVector(c(0f), c(0.25f), c(0f)), Optional.of(orbital), Optional.empty(),
                FxSimulationSpace.LOCAL, Optional.empty(), false, Optional.empty(), Optional.of(noise));
        FxBloomBinding bind = layerBloom(p, true, BLOOM_T, "tcclib_teshin_spark");
        FxMaterial particleMat = sparkStarMaterial();
        FxTrailSpec trail = trail(0.6f, 0.25f, 3, 0.03f, taper(0.10f, 0.01f), true, false, true, true,
                bind, FxTrailWidthBasis.WORLD_HALF_WIDTH, sparkStarMaterial());
        FxParticleEmitter emitter = new FxParticleEmitter("teshin_spark", true, particleSpace(p), Optional.empty(), transform(),
                emission, birth, over, motion, Optional.of(trail), particleMat, bind);
        return new FxEffectDefinition(id(TESHIN_SPARK), 0x57454010L, bloom, List.of(emitter), List.of(), Map.of());
    }

    // ------------------------------------------------------------------ 5: riven pillar (+ spiral)

    private static FxEffectDefinition rivenPillar(FxKernelProfile p, FxBloomProfile bloom) {
        boolean legacy = p.isLegacy();
        float rise = CENTER_Y - PILLAR_BASE_Y;
        // Central twin-column, ACTIVE only: the controller still ensures/starts riven_pillar exclusively on
        // the ACTIVE (converting) transition and retires it on exit, so both stream layers exist only while
        // the Riven workbench is ACTIVE. Outer = wide dim oxblood sheath; inner = tight brighter scarlet core.
        FxColumnStream.Spec outerSpec = pillarStreamSpec(p, PILLAR_OUTER_EMITTER_PREFIX, PILLAR_OUTER_RATE, PILLAR_OUTER_MAX,
                PILLAR_OUTER_HALF_SIZE, PILLAR_OUTER_SPAWN_RADIUS, K_DARK, PILLAR_OUTER_LEGACY_CHANNEL,
                pillarOuterRamp(), pillarOuterAlpha());
        FxColumnStream.Spec innerSpec = pillarStreamSpec(p, PILLAR_INNER_EMITTER_PREFIX, PILLAR_INNER_RATE, PILLAR_INNER_MAX,
                PILLAR_INNER_HALF_SIZE, PILLAR_INNER_SPAWN_RADIUS, K_CORE, PILLAR_INNER_LEGACY_CHANNEL,
                pillarInnerRamp(), streamAlpha());
        List<FxParticleEmitter> emitters = new ArrayList<>(3);
        emitters.addAll(FxColumnStream.emitters(p, outerSpec));
        emitters.addAll(FxColumnStream.emitters(p, innerSpec));

        // kuva_spiral: unchanged authored body + trail, still the only ribbon owner and the only Bloom-off layer here.
        FxBloomBinding off = layerBloom(p, false, 0xFFFFFFFF, "tcclib_riven_pillar");

        FxSpawnShapeSpec cone = new FxSpawnShapeSpec(FxSpawnShape.CONE, 0.16f, 0f, new FxVec3(0f, 1f, 0f), FxRadialDistribution.VERSION_PROFILE, 1.0f);
        FxParticleBirth birth = new FxParticleBirth(cone, cone, range(legacy, 20f, 26f, false), range(legacy, 0.55f, 0.70f, true),
                c(0.05f), new FxColorSource.Solid(new FxColor(1f, 1f, 1f, 1f)), 0f, new FxVec3(0f, PILLAR_BASE_Y, 0f));
        FxBurst burst = new FxBurst(range(legacy, 4f, 7f, false), c(48f), 0, 0);
        FxEmission emission = new FxEmission(p.exactTimingProfileId(), c(0f), Optional.of(burst), 24, 0, 240, true);
        FxColorGradient life = new FxColorGradient(
                List.of(new FxRgbStop(0f, 0.45f, 0.05f, 0.10f),
                        new FxRgbStop(0.55f, 0.62f, 0.10f, 0.14f),
                        new FxRgbStop(1f, 0.66f, 0.15f, 0.09f)),
                List.of(alpha(0f, 0f), alpha(0.1f, 1f), alpha(0.85f, 0.9f), alpha(1f, 0f)));
        FxParticleOverLifetime over = new FxParticleOverLifetime(
                new FxNumber.CurveValue(ecb(0f, 1f, 0f, 1f, 0.3f, 0.85f, 0.7f, 0.45f, 1f, 0f)),
                new FxColorSource.Gradient(life), c(0f));
        FxOrbital orbital = new FxOrbital(FxOrbitalMode.ANGULAR_VELOCITY, new FxVector(c(0f), c(4.0f), c(0f)), ZERO_VEC, c(1f), Optional.empty(), Optional.empty());
        FxMotion motion = new FxMotion(new FxVector(c(0f), c(0f), c(0f)), Optional.of(orbital), Optional.empty(),
                FxSimulationSpace.LOCAL, Optional.empty(), false, Optional.empty(), Optional.empty());
        // C3b riven-calibration real-jar oracle: both kuva_spiral body and its attached trail use the
        // same vanilla 8x8 crisp particle sprite as Teshin spark (TextureMaterial minecraft:glow.png,
        // additive depth-tested/no-depth-write, cull enabled, depth-independent authored dark red).
        // Use our own closed-form four-point sprite instead of the old soft radial 64x64 glow.
        FxMaterial particleMat = rivenSpiralMaterial();
        FxTrailSpec trail = trail(1.0f, 0.35f, 8, 0.03f, taper(0.025f, 0.003f), false, true, true, false,
                off, FxTrailWidthBasis.WORLD_HALF_WIDTH, rivenSpiralMaterial());
        FxParticleEmitter spiral = new FxParticleEmitter("kuva_spiral", true, particleSpace(p), Optional.empty(), transform(),
                emission, birth, over, motion, Optional.of(trail), particleMat, off);
        emitters.add(spiral);
        Map<String, FxNumber> params = new LinkedHashMap<>();
        params.put("authored.pillarRise", c(rise));
        params.put("authored.burstIntervalTicks", c(48f));
        params.put("authored.burstCountMin", c(4f));
        params.put("authored.burstCountMax", c(7f));
        params.put("pillarStream.columns", c(outerSpec.columns().size() + innerSpec.columns().size()));
        params.put("pillarStream.totalParticleBudget", c(outerSpec.totalParticleBudget() + innerSpec.totalParticleBudget()));
        params.put("pillarStream.steadyStateLiveTotal", c(outerSpec.steadyStateLiveTotal() + innerSpec.steadyStateLiveTotal()));
        putStreamParameters(params, "pillarStream.outer.", outerSpec);
        putStreamParameters(params, "pillarStream.inner.", innerSpec);
        return new FxEffectDefinition(id(RIVEN_PILLAR), 0x57454020L, bloom, List.copyOf(emitters), List.of(), Collections.unmodifiableMap(params));
    }

    /**
     * Riven central twin-column binding of the shared stream factory. Both layers use the ONE runtime
     * anchor {@code pillar_base} -- the live base of the central column at the host block axis -- and the
     * authored rise to the nominal floating-core centre. The core bobs +-0.045 blocks around that nominal
     * centre; as with the corner streams the emitter is rotation-anchored to the nominal target, not a
     * moving-target tracker. Travel time, birth speed, cone angle and looping duration are the same
     * authored stream constants as the corner columns; rate, cap, thickness, birth radius, colour and
     * Bloom binding remain layer-specific.
     */
    private static FxColumnStream.Spec pillarStreamSpec(FxKernelProfile p, String emitterIdPrefix, float ratePerTick, int maxParticlesPerColumn,
                                                        float halfSize, float spawnRadius, int legacyTint, String legacyChannel,
                                                        List<FxRgbStop> rgbStops, List<FxAlphaStop> alphaStops) {
        float rise = CENTER_Y - PILLAR_BASE_Y;
        List<FxColumnStream.Column> columns = List.of(new FxColumnStream.Column(ANCHOR_PILLAR_BASE, 0f, rise, 0f));
        FxBloomBinding binding = layerBloom(p, true, legacyTint, legacyChannel);
        return new FxColumnStream.Spec(emitterIdPrefix, columns, STREAM_LIFE_TICKS, ratePerTick, maxParticlesPerColumn,
                halfSize, spawnRadius, STREAM_CONE_ANGLE_DEGREES, STREAM_BIRTH_SPEED, STREAM_DURATION_TICKS,
                rgbStops, alphaStops, streamMaterial(), binding);
    }

    /**
     * Outer central sheath RGB ramp (white birth colour * this ramp): deep oxblood around the column,
     * dimming towards the core. Authored for additive particles on a short vertical column, so the green
     * and blue components stay far below red and do not accumulate to white.
     */
    private static List<FxRgbStop> pillarOuterRamp() {
        return List.of(new FxRgbStop(0f, 0.82f, 0.105f, 0.145f),
                new FxRgbStop(0.28f, 0.74f, 0.065f, 0.105f),
                new FxRgbStop(0.66f, 0.62f, 0.045f, 0.085f),
                new FxRgbStop(1f, 0.46f, 0.03f, 0.06f));
    }

    /** Outer sheath alpha plane: softer than the corner streams, fades in above the base and out before the core. */
    private static List<FxAlphaStop> pillarOuterAlpha() {
        return List.of(alpha(0f, 0f), alpha(0.12f, 0.62f), alpha(0.36f, 0.80f), alpha(0.72f, 0.66f), alpha(1f, 0f));
    }

    /**
     * Inner central core RGB ramp (white birth colour * this ramp): a hotter scarlet/ember core that is
     * still red-dominant at every lifetime sample. Its tighter sprites and higher rate make the inner
     * layer brighter and denser than the outer sheath without approaching white additive saturation.
     */
    private static List<FxRgbStop> pillarInnerRamp() {
        return List.of(new FxRgbStop(0f, 1.00f, 0.34f, 0.25f),
                new FxRgbStop(0.20f, 0.99f, 0.20f, 0.145f),
                new FxRgbStop(0.60f, 0.96f, 0.12f, 0.11f),
                new FxRgbStop(1f, 0.84f, 0.07f, 0.08f));
    }

    /**
     * Stream material shared by all four corner effects (both themes): own soft radial glow sprite
     * tinted by the particle's lifetime colour, LINEAR sampled, additive, depth-tested without depth
     * write, camera-facing. No new asset: reuses the existing regular {@code tcclib:fx/glow_soft}.
     * Deliberately no trail/ribbon, so a stream can never leave a dangling tail.
     */
    private static FxMaterial streamMaterial() {
        return new FxMaterial(OWN_GLOW, FxTextureFilter.LINEAR, FxBlendMode.ADDITIVE, true, false, false, false,
                FxDisplayPlane.CAMERA_FACING, Optional.of(OWN_SHADER), "");
    }

    // ------------------------------------------------------------------ shared builders

    /**
     * Authored space is WORLD on both lines, and modern workbench definitions use WORLD again after
     * C3a: the real 2.2.12 TileParticle.setup applies the emitter/host world transform once at birth
     * into the stored simulation coordinates (verified by modern-spawn-oracle for identity,
     * translation, rotation, scale and post-birth host movement). WORLD particles keep that birth
     * pose and do not follow later host movement; LOCAL particles follow. Host scale is 1 here.
     */
    private static FxSimulationSpace particleSpace(FxKernelProfile p) {
        return FxSimulationSpace.WORLD;
    }

    private static FxBloomBinding layerBloom(FxKernelProfile p, boolean enabled, int legacyArgb, String legacyChannel) {
        if (p.isLegacy()) return new FxBloomBinding(enabled, color(legacyArgb), legacyChannel);
        // modern GLOBAL_POST: one shared channel, blur chain and composite. The authored per-layer switch
        // still gates whether this layer may write the independent emissive mask (FxBloomSettings
        // .layerFeedsEmissionMask); tint stays neutral because the channel tint is applied only once in
        // the final composite. Disabled layers keep drawing in the main pass, they just never bloom.
        return new FxBloomBinding(enabled, new FxColor(1f, 1f, 1f, 1f), "tcclib_wb_global");
    }

    private static FxMaterial glowMaterial(FxBlendMode blend) {
        return new FxMaterial(OWN_GLOW, FxTextureFilter.LINEAR, blend, true, false, false, false,
                FxDisplayPlane.CAMERA_FACING, Optional.of(OWN_SHADER), "");
    }

    /**
     * C3b Teshin spark material (particle body and attached short trail). The authored asset uses the
     * 8x8 crisp four-point vanilla particle sprite NEAREST-sampled with additive SRC_ALPHA/ONE colour,
     * depth test on and depth write off. Our own replacement is a closed-form procedural sprite of the
     * same texel resolution/sharpness and its own grayscale shading; only the Teshin spark uses it.
     */
    private static FxMaterial sparkStarMaterial() {
        return new FxMaterial(OWN_SPARK_STAR, FxTextureFilter.NEAREST, FxBlendMode.ADDITIVE, true, false, false, false,
                FxDisplayPlane.CAMERA_FACING, Optional.of(OWN_SHADER), "");
    }

    /**
     * C3b riven-calibration: real Photon 1.1.17 reports the same authored sprite/filter/blend for
     * kuva_spiral body and trail as Teshin spark, plus cull=true for both layers. Reuse the own
     * procedural four-point sprite; keep this separate from the Teshin material so its cull state
     * cannot silently change the already measured spark fix.
     */
    private static FxMaterial rivenSpiralMaterial() {
        return new FxMaterial(OWN_SPARK_STAR, FxTextureFilter.NEAREST, FxBlendMode.ADDITIVE, true, false, true, false,
                FxDisplayPlane.CAMERA_FACING, Optional.of(OWN_SHADER), "");
    }

    private static FxTrailSpec trail(float ratio, float lifeFraction, int configuredTime, float minVertexDistance, FxCurve width,
                                     boolean sizeAffectsWidth, boolean dieWithParticles, boolean inheritParticleColor, boolean enabledLegacyBloom,
                                     FxBloomBinding bloomBinding, FxTrailWidthBasis basis, FxMaterial trailMaterial) {
        FxColorSource white = new FxColorSource.Solid(new FxColor(1f, 1f, 1f, 1f));
        return new FxTrailSpec(ratio, new FxTrailLifetime.FractionOfParticleLife(c(lifeFraction), true), c(configuredTime),
                new FxNumber.CurveValue(width), basis, sizeAffectsWidth, dieWithParticles, inheritParticleColor,
                white, white, trailMaterial, bloomBinding, false, minVertexDistance,
                FxTrailUvMode.STRETCH, new FxVec2(1f, 1f), true, true);
    }

    private static FxTransform transform() {
        return new FxTransform(new FxVec3(0f, 0f, 0f), FxQuat.IDENTITY, ONE);
    }

    private static FxNumber range(boolean legacy, float min, float max, boolean decimals) {
        return new FxNumber.RandomRange(min, max, legacy ? Optional.of(decimals) : Optional.empty());
    }

    private static FxNumber c(float value) {
        return new FxNumber.Constant(value);
    }

    private static FxAlphaStop alpha(float position, float value) {
        return new FxAlphaStop(position, value);
    }

    private static FxColor color(int argb) {
        return new FxColor(((argb >> 16) & 0xff) / 255f, ((argb >> 8) & 0xff) / 255f, (argb & 0xff) / 255f, ((argb >>> 24) & 0xff) / 255f);
    }

    /** GradientColor(from, to): RGB stops at 0 and 1, opaque alpha at both ends. */
    private static FxColorSource.Gradient gradient(int from, int to) {
        FxColor a = color(from), b = color(to);
        return new FxColorSource.Gradient(new FxColorGradient(
                List.of(new FxRgbStop(0f, a.red(), a.green(), a.blue()),
                        new FxRgbStop(1f, b.red(), b.green(), b.blue())),
                List.of(alpha(0f, 1f), alpha(1f, 1f))));
    }

    private static FxColorSource randomBetween(FxColorSource first, FxColorSource second, FxRandomBinding binding) {
        return new FxColorSource.RandomBetween(first, second, binding, SAL_ENABLED);
    }

    /** Curve(min,max,lower,upper,default,...) value = lower+(upper-lower)*BezierY(t); Bezier built from the 8 ECB floats. */
    private static FxCurve ecb(float lower, float upper, float px0, float py0, float cx0, float cy0, float cx1, float cy1, float px1, float py1) {
        FxCubicSegment seg = new FxCubicSegment(new FxVec2(px0, py0), new FxVec2(cx0, cy0), new FxVec2(cx1, cy1), new FxVec2(px1, py1));
        return new FxCurve(lower, upper, List.of(seg));
    }

    /** taperCurve(head, tail): ECBCurves(0, tail/head, .3, tail/head+.1, .7, .6, 1, 1), lower=0, upper=head. */
    private static FxCurve taper(float head, float tail) {
        float ty = tail / head;
        return ecb(0f, head, 0f, ty, 0.3f, ty + 0.1f, 0.7f, 0.6f, 1f, 1f);
    }
}
