package com.xlxyvergil.tcclib.fx.contract.shard.fxmath;

import com.xlxyvergil.tcclib.client.fx.api.FxAlphaStop;
import com.xlxyvergil.tcclib.client.fx.api.FxColor;
import com.xlxyvergil.tcclib.client.fx.api.FxColorGradient;
import com.xlxyvergil.tcclib.client.fx.api.FxColorSource;
import com.xlxyvergil.tcclib.client.fx.api.FxCubicSegment;
import com.xlxyvergil.tcclib.client.fx.api.FxCurve;
import com.xlxyvergil.tcclib.client.fx.api.FxNumber;
import com.xlxyvergil.tcclib.client.fx.api.FxRandomBinding;
import com.xlxyvergil.tcclib.client.fx.api.FxRgbStop;
import com.xlxyvergil.tcclib.client.fx.api.FxVec2;
import com.xlxyvergil.tcclib.fx.contract.FxMathService;

import java.util.List;

/**
 * fx-math public implementation: independent numeric evaluators for the frozen fx.api carriers.
 * Pure Java, no Minecraft / GL / Photon / LDLib import or reflection. The same source is compiled
 * in both TCCLib lines; version behaviour is explicit through {@link #profile()}.
 *
 * <p>VERIFIED_ORACLE (C0 real-jar fixtures, see C0-MATH-HANDOFF.md): curve mapping for authored
 * single/multi segment inputs including vertical handles and degenerate x widths; independent
 * RGB/alpha gradient evaluation and ARGB quantisation; legacy decimal/integer random range
 * policies; modern continuous random range; random-gradient ARGB blend; legacy and default
 * modern random-curve response to an injected coefficient.</p>
 *
 * <p>C0-R1 range dispatch: {@code FxNumber.RandomRange} carries the explicit
 * {@code Optional<Boolean> legacyIsDecimals}. {@link #evalNumber} selects the exact legacy
 * integer or decimal policy from that bit, and modern continuous-double policy only when the
 * field is absent. Missing legacy bit, or a non-empty legacy bit on modern, fails fast with a
 * diagnostic instead of guessing or ignoring it; there is no default decimal fallback for
 * legacy. {@link #evalNumber} returns float (Photon getFloat narrowing); raw modern double is
 * available from {@link #evalRandomRangeDouble}.</p>
 *
 * <p>Other boundaries: modern {@code RandomCurve.envelope}, non-default {@code CurveWrap} and
 * {@code GradientMode} Fixed/PerceptualBlend are not carried; archived/generated resources use
 * defaults, tested here. Future imported resources that use a non-default value must be rejected
 * as unsupported rather than silently evaluated with defaults; fx-math has no carrier for them.
 * {@code FxNumber.RandomCurve} has no binding/salt: the kernel/module slot caches one stable
 * coefficient per owner and injects it; never call nextFloat per frame. Continuous noise is
 * intentionally NOT stubbed: no candidate noise implementation is claimed in C0 (raw oracle
 * samples are preserved for the next slice).</p>
 */
public final class FxMath implements FxMathService {

    private static final FxMath LEGACY = new FxMath(FxMathProfile.LEGACY_1_20_1);
    private static final FxMath MODERN = new FxMath(FxMathProfile.MODERN_1_21_1);
    private static final long MIX_DECISION_DOMAIN = 0x4D49585F4D49584CL;
    private static final long MIX_FACTOR_DOMAIN = 0x9E3779B97F4A7C15L;

    private final FxMathProfile profile;

    private FxMath(FxMathProfile profile) {
        this.profile = profile;
    }

    public static FxMath forProfile(FxMathProfile profile) {
        if (profile == null) throw new NullPointerException("profile");
        return profile == FxMathProfile.LEGACY_1_20_1 ? LEGACY : MODERN;
    }

    public static FxMath legacy() {
        return LEGACY;
    }

    public static FxMath modern() {
        return MODERN;
    }

    public FxMathProfile profile() {
        return profile;
    }

    // ------------------------------------------------------------------ curves

    /**
     * Evaluates the normalized Bezier y (before lower/upper mapping) with the profile's actual
     * segment selection. Rejects an empty segment list explicitly with IllegalArgumentException
     * (the real jar throws an index exception; no numeric result exists for an empty curve).
     */
    public float sampleNormalized(FxCurve curve, float t) {
        if (curve == null) throw new NullPointerException("curve");
        List<FxCubicSegment> segments = curve.segments();
        if (segments.isEmpty()) {
            throw new IllegalArgumentException("FxCurve has no Bezier segments; no numeric value is defined");
        }
        return profile == FxMathProfile.LEGACY_1_20_1 ? legacyCurveY(segments, t) : modernCurveY(segments, t);
    }

    /**
     * Final authored value: {@code lower + (upper - lower) * normalized}. lower/upper are real
     * bounds, not min/max clamps; t outside the first/last x (and NaN/+Infinity) follows the real
     * jar's endpoint fallback, -Infinity/values below the first segment start follow the first
     * anchor. No hidden clamp to [lower,upper] is applied.
     */
    public float evalCurve(FxCurve curve, float t) {
        if (curve == null) throw new NullPointerException("curve");
        float y = sampleNormalized(curve, t);
        float lower = curve.lower();
        float upper = curve.upper();
        return lower + (upper - lower) * y;
    }

    private static float legacyCurveY(List<FxCubicSegment> segments, float t) {
        FxCubicSegment first = segments.get(0);
        float y = first.start().y();
        boolean found = t < first.start().x();
        if (!found) {
            for (FxCubicSegment seg : segments) {
                if (t >= seg.start().x() && t <= seg.end().x()) {
                    float u = (t - seg.start().x()) / (seg.end().x() - seg.start().x());
                    y = legacyPointY(seg, u);
                    found = true;
                    break;
                }
            }
        }
        if (!found) y = segments.get(segments.size() - 1).end().y();
        return y;
    }

    private static float legacyPointY(FxCubicSegment seg, float u) {
        FxVec2 p0 = seg.start();
        FxVec2 c0 = seg.control0();
        FxVec2 c1 = seg.control1();
        FxVec2 p1 = seg.end();
        // 1.20 LDLib ExplicitCubicBezierCurve2.getPoint: vertical first handle is a step branch
        // even when its y equals the endpoint; analytic Bernstein y otherwise (u is local x ratio).
        if (c0.x() == p0.x()) {
            return c0.y() > p0.y() ? p0.y() : p1.y();
        }
        if (c1.x() == p1.x()) {
            return c1.y() > p1.y() ? p1.y() : p0.y();
        }
        return (float) cubicBezierY(u, p0.y(), c0.y(), c1.y(), p1.y());
    }

    private static float modernCurveY(List<FxCubicSegment> segments, float t) {
        FxCubicSegment first = segments.get(0);
        float y = first.start().y();
        boolean found = t < first.start().x();
        if (!found) {
            for (FxCubicSegment seg : segments) {
                if (t >= seg.start().x() && t <= seg.end().x()) {
                    float dx = seg.end().x() - seg.start().x();
                    if (dx <= 0.0f) {
                        y = seg.end().y();
                    } else {
                        y = modernSegmentY(seg, (t - seg.start().x()) / dx);
                    }
                    found = true;
                    break;
                }
            }
        }
        if (!found) y = segments.get(segments.size() - 1).end().y();
        return y;
    }

    /**
     * Photon 2.2.12 ECBCurves -> LDLib2 ExplicitCubicBezierCurve2.getY(localXFraction).
     * Independent implementation of the observed step-hold rules, fast path for the linear
     * 1/3,2/3 handles and bounded Newton/bisection parameter solve.
     */
    private static float modernSegmentY(FxCubicSegment seg, float t) {
        FxVec2 p0 = seg.start();
        FxVec2 c0 = seg.control0();
        FxVec2 c1 = seg.control1();
        FxVec2 p1 = seg.end();
        if (c0.x() == p0.x() && c0.y() != p0.y()) {
            return c0.y() > p0.y() ? p0.y() : p1.y();
        }
        if (c1.x() == p1.x() && c1.y() != p1.y()) {
            return c1.y() > p1.y() ? p1.y() : p0.y();
        }
        if (Float.isNaN(t) || t <= 0.0f) return p0.y();
        if (t >= 1.0f) return p1.y();
        float dx = p1.x() - p0.x();
        if (dx <= 0.0f) return p1.y();
        double a = clamp01((double) (c0.x() - p0.x()) / (double) dx);
        double b = clamp01((double) (c1.x() - p0.x()) / (double) dx);
        double u;
        if (Math.abs(a - 1.0 / 3.0) <= 1.0e-6 && Math.abs(b - 2.0 / 3.0) <= 1.0e-6) {
            u = (double) t;
        } else {
            u = solveParameterForX(a, b, (double) t);
        }
        return (float) cubicBezierY(u, p0.y(), c0.y(), c1.y(), p1.y());
    }

    private static double clamp01(double v) {
        if (Double.isNaN(v)) return Double.NaN;
        if (v < 0.0) return 0.0;
        if (v > 1.0) return 1.0;
        return v;
    }

    private static double cubicBezierY(double u, float y0, float y1, float y2, float y3) {
        double mt = 1.0 - u;
        double p0 = mt * mt * mt * (double) y0;
        double p1 = 3.0 * mt * mt * u * (double) y1;
        double p2 = 3.0 * mt * u * u * (double) y2;
        double p3 = u * u * u * (double) y3;
        return p0 + p1 + p2 + p3;
    }

    /**
     * Parameter u for the x polynomial of control fractions a,b (handle x positions normalized
     * to the segment width, clamped 0..1) at target x. Safeguarded Newton with bisection fallback,
     * max 40 iterations, tolerance max(1e-7, 4*ulp(x)). Standard numeric root finding.
     */
    private static double solveParameterForX(double a, double b, double x) {
        double lo = 0.0;
        double hi = 1.0;
        double u = x;
        double eps = Math.max(1.0e-7, 4.0 * Math.ulp(x));
        for (int i = 0; i < 40; i++) {
            double mt = 1.0 - u;
            double u2 = u * u;
            double f = 3.0 * mt * mt * u * a + 3.0 * mt * u2 * b + u2 * u - x;
            if (Math.abs(f) <= eps) return u;
            if (f < 0.0) lo = u;
            else hi = u;
            double df = 3.0 * (mt * mt * a + 2.0 * mt * u * (b - a) + u2 * (1.0 - b));
            double next = df > 1.0e-12 ? u - f / df : Double.NaN;
            u = (next > lo && next < hi) ? next : 0.5 * (lo + hi);
        }
        return u;
    }

    // ------------------------------------------------------------------ gradients / colours

    /**
     * Evaluates an independent RGB/alpha gradient to packed ARGB exactly as the real default
     * Blend path quantises it: each plane linearly interpolates authored stops in list order
     * using the first inclusive segment that contains t, endpoints fall back to first/last,
     * NaN from zero-width duplicate endpoints flows into the (int) channel cast, then each
     * channel is ({@code (int)(c*255)}) clamped only above 255. RGB and alpha positions are never
     * merged, sorted or deduplicated. Empty planes are rejected explicitly.
     */
    public int evalGradient(FxColorGradient gradient, float t) {
        if (gradient == null) throw new NullPointerException("gradient");
        if (gradient.rgbStops().isEmpty() || gradient.alphaStops().isEmpty()) {
            throw new IllegalArgumentException("FxColorGradient planes must be resolved/non-empty; empty plane has no numeric value");
        }
        float alpha = alphaPlane(gradient.alphaStops(), t);
        float r;
        float g;
        float b;
        if (profile == FxMathProfile.LEGACY_1_20_1) {
            r = legacyRgbChannel(gradient.rgbStops(), t, 1);
            g = legacyRgbChannel(gradient.rgbStops(), t, 2);
            b = legacyRgbChannel(gradient.rgbStops(), t, 3);
        } else {
            int seg = modernRgbSegment(gradient.rgbStops(), t);
            if (seg < 0) {
                FxRgbStop stop = seg == -1 ? gradient.rgbStops().get(0) : gradient.rgbStops().get(gradient.rgbStops().size() - 1);
                r = stop.red();
                g = stop.green();
                b = stop.blue();
            } else {
                FxRgbStop a = gradient.rgbStops().get(seg);
                FxRgbStop c = gradient.rgbStops().get(seg + 1);
                r = lerpPlane(a.position(), a.red(), c.position(), c.red(), t);
                g = lerpPlane(a.position(), a.green(), c.position(), c.green(), t);
                b = lerpPlane(a.position(), a.blue(), c.position(), c.blue(), t);
            }
        }
        return packArgb(alpha, r, g, b);
    }

    /** Alpha plane: same ordered linear rule in both LDLib generations. */
    private static float alphaPlane(List<FxAlphaStop> stops, float t) {
        FxAlphaStop first = stops.get(0);
        float value = first.alpha();
        boolean found = t < first.position();
        if (!found) {
            for (int i = 0; i < stops.size() - 1; i++) {
                FxAlphaStop a = stops.get(i);
                FxAlphaStop b = stops.get(i + 1);
                if (t >= a.position() && t <= b.position()) {
                    value = lerpPlane(a.position(), a.alpha(), b.position(), b.alpha(), t);
                    found = true;
                    break;
                }
            }
        }
        if (!found) value = stops.get(stops.size() - 1).alpha();
        return value;
    }

    /** Legacy LDLib keeps four separate planes; rgbStop carries the same ordered positions. */
    private static float legacyRgbChannel(List<FxRgbStop> stops, float t, int channel) {
        FxRgbStop first = stops.get(0);
        float value = rgbValue(first, channel);
        boolean found = t < first.position();
        if (!found) {
            for (int i = 0; i < stops.size() - 1; i++) {
                FxRgbStop a = stops.get(i);
                FxRgbStop b = stops.get(i + 1);
                if (t >= a.position() && t <= b.position()) {
                    value = lerpPlane(a.position(), rgbValue(a, channel), b.position(), rgbValue(b, channel), t);
                    found = true;
                    break;
                }
            }
        }
        if (!found) value = rgbValue(stops.get(stops.size() - 1), channel);
        return value;
    }

    private static float rgbValue(FxRgbStop stop, int channel) {
        switch (channel) {
            case 1:
                return stop.red();
            case 2:
                return stop.green();
            case 3:
                return stop.blue();
            default:
                throw new IllegalArgumentException("channel " + channel);
        }
    }

    private static int modernRgbSegment(List<FxRgbStop> stops, float t) {
        if (t < stops.get(0).position()) return -1;
        for (int i = 0; i < stops.size() - 1; i++) {
            if (t >= stops.get(i).position() && t <= stops.get(i + 1).position()) return i;
        }
        return -2;
    }

    /** Ordered linear blend shared by gradient planes: y0*(x1-t)/(x1-x0) + y1*(t-x0)/(x1-x0). */
    private static float lerpPlane(float x0, float y0, float x1, float y1, float t) {
        return y0 * (x1 - t) / (x1 - x0) + y1 * (t - x0) / (x1 - x0);
    }

    private static int channelByte(float value) {
        int i = (int) (value * 255.0f);
        if (i > 255) i = 255;
        return i;
    }

    private static int packArgb(float alpha, float red, float green, float blue) {
        int a = channelByte(alpha);
        int r = channelByte(red);
        int g = channelByte(green);
        int b = channelByte(blue);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /**
     * Resolves the fx.api colour carriers at time t using owner-bound stable randomness.
     * Solid/Gradient and RandomBetween (the authored RandomGradient/RandomColor blend) are
     * oracle-verified. Mix is an independent candidate extension: no authored candidate uses
     * fx.api Mix and no one-to-one Photon primitive was identified; it blends two resolved ARGB
     * values with the same channel rule and caches the factor decision on the declared binding.
     * It is not labelled oracle-verified.
     */
    public int evalColor(FxColorSource source, float t, FxStableRandom instanceRandom,
                         FxStableRandom emitterRandom, FxStableRandom particleRandom) {
        if (source == null) throw new NullPointerException("source");
        if (source instanceof FxColorSource.Solid solid) {
            FxColor c = solid.color();
            return packArgb(c.alpha(), c.red(), c.green(), c.blue());
        }
        if (source instanceof FxColorSource.Gradient gradient) {
            return evalGradient(gradient.gradient(), t);
        }
        if (source instanceof FxColorSource.RandomBetween between) {
            int first = evalColor(between.first(), t, instanceRandom, emitterRandom, particleRandom);
            int second = evalColor(between.second(), t, instanceRandom, emitterRandom, particleRandom);
            float u = ownerFor(between.binding(), instanceRandom, emitterRandom, particleRandom).decision(between.salt());
            return blendArgb(first, second, u);
        }
        if (source instanceof FxColorSource.Mix mix) {
            int first = evalColor(mix.first(), t, instanceRandom, emitterRandom, particleRandom);
            int second = evalColor(mix.second(), t, instanceRandom, emitterRandom, particleRandom);
            FxStableRandom owner = ownerFor(mix.binding(), instanceRandom, emitterRandom, particleRandom);
            long tag = MIX_DECISION_DOMAIN ^ (((long) source.hashCode()) << 32) ^ (mix.binding().ordinal() * 0x9E3779B1L);
            float factor = evalNumberWithOwner(mix.factor(), t, owner, tag);
            return blendArgb(first, second, factor);
        }
        throw new IllegalArgumentException("unknown FxColorSource: " + source.getClass().getName());
    }

    private static FxStableRandom ownerFor(FxRandomBinding binding, FxStableRandom instance, FxStableRandom emitter, FxStableRandom particle) {
        FxStableRandom owner = binding == FxRandomBinding.INSTANCE ? instance : binding == FxRandomBinding.EMITTER ? emitter : particle;
        if (owner == null) throw new NullPointerException("No FxStableRandom supplied for binding " + binding);
        return owner;
    }

    /** Random-gradient / random-colour blend observed in ColorUtils.blendColor and blendRGBColor. */
    public int blendArgb(int first, int second, float factor) {
        float a = lerpChannel(factor, alpha8(first), alpha8(second));
        float r = lerpChannel(factor, red8(first), red8(second));
        float g = lerpChannel(factor, green8(first), green8(second));
        float b = lerpChannel(factor, blue8(first), blue8(second));
        return packArgb(a, r, g, b);
    }

    private static float lerpChannel(float delta, float start, float end) {
        return start + delta * (end - start);
    }

    private static float alpha8(int argb) {
        return ((argb >> 24) & 255) / 255.0f;
    }

    private static float red8(int argb) {
        return ((argb >> 16) & 255) / 255.0f;
    }

    private static float green8(int argb) {
        return ((argb >> 8) & 255) / 255.0f;
    }

    private static float blue8(int argb) {
        return (argb & 255) / 255.0f;
    }

    // ------------------------------------------------------------------ numeric inputs

    /**
     * Evaluates a pure numeric carrier with a caller-supplied already-sampled random coefficient
     * in [0,1). Constant/CurveValue ignore the coefficient. RandomRange dispatches strictly from
     * its authored {@code legacyIsDecimals} field: legacy true = decimal Float policy, legacy false
     * = integer-truncated policy, modern empty = continuous double policy narrowed to float here.
     * Legacy missing flag or modern non-empty flag throws IllegalArgumentException before any
     * numeric work. RandomCurve uses the profile's curve mixing rule. This method itself draws no
     * randomness, making numeric tests deterministic. Kernel callers must store the coefficient
     * with its declared owner.
     */
    public float evalNumber(FxNumber number, float t, float random01) {
        if (number == null) throw new NullPointerException("number");
        if (number instanceof FxNumber.Constant constant) return constant.value();
        if (number instanceof FxNumber.CurveValue curve) return evalCurve(curve.curve(), t);
        if (number instanceof FxNumber.RandomRange range) {
            return evalRange(range, random01, rangePolicyFor(range));
        }
        if (number instanceof FxNumber.RandomCurve randomCurve) {
            return evalRandomCurve(randomCurve.first(), randomCurve.second(), t, random01);
        }
        throw new IllegalArgumentException("unknown FxNumber: " + number.getClass().getName());
    }

    /** Mix factor evaluation: only RandomRange/RandomCurve consume a stable owner coefficient. */
    private float evalNumberWithOwner(FxNumber number, float t, FxStableRandom owner, long tag) {
        if (number instanceof FxNumber.RandomRange || number instanceof FxNumber.RandomCurve) {
            return evalNumber(number, t, owner.decision(tag ^ MIX_FACTOR_DOMAIN));
        }
        return evalNumber(number, t, 0.0f);
    }

    /**
     * Maps the carried authored flag to its one exact policy for this profile. This is the only
     * policy selection used by {@link #evalNumber}. Legacy requires Optional.of(true/false);
     * modern requires Optional.empty(). No bounds heuristic is ever applied.
     */
    public FxRangePolicy rangePolicyFor(FxNumber.RandomRange range) {
        if (range == null) throw new NullPointerException("range");
        if (profile == FxMathProfile.LEGACY_1_20_1) {
            if (!range.legacyIsDecimals().isPresent()) {
                throw new IllegalArgumentException("Legacy fx-math RandomRange is missing legacyIsDecimals; "
                        + "authored 1.20 RandomConstant always has isDecimals and the policy is never inferred from bounds");
            }
            return range.legacyIsDecimals().get().booleanValue()
                    ? FxRangePolicy.LEGACY_FLOAT_DECIMALS : FxRangePolicy.LEGACY_INTEGER_TRUNCATED;
        }
        if (range.legacyIsDecimals().isPresent()) {
            throw new IllegalArgumentException("Modern fx-math RandomRange must carry Optional.empty() legacyIsDecimals; "
                    + "the 1.21 RandomConstant format has no legacy flag and a supplied flag is not ignored");
        }
        return FxRangePolicy.MODERN_DOUBLE;
    }

    /**
     * Explicit-policy random-range evaluation. The policy is checked against the authored flag
     * via {@link #rangePolicyFor}; a conflict is rejected, never silently overridden. Returning
     * float is the kernel-facing value. See {@link #evalRandomRangeDouble} for the raw Double
     * result of the modern jar (random ranges are continuous there even when authored with ints).
     */
    public float evalRange(FxNumber.RandomRange range, float random01, FxRangePolicy policy) {
        FxRangePolicy required = rangePolicyFor(range);
        if (policy == null) throw new NullPointerException("policy");
        if (policy != required) {
            throw new IllegalArgumentException("RandomRange policy " + policy + " conflicts with authored legacyIsDecimals="
                    + range.legacyIsDecimals() + " on profile " + profile + "; required " + required);
        }
        return (float) evalRandomRangeDouble(range, random01, policy);
    }

    /**
     * Raw numeric result of RandomConstant.get as a double (legacy float/int values widened after
     * their float/int arithmetic; modern keeps full double arithmetic). Value is exactly the
     * jar's Number.doubleValue() for the fixed supplied random. Draws no randomness itself.
     */
    public double evalRandomRangeDouble(FxNumber.RandomRange range, float random01, FxRangePolicy policy) {
        if (range == null) throw new NullPointerException("range");
        FxRangePolicy required = rangePolicyFor(range);
        if (policy == null) throw new NullPointerException("policy");
        if (policy != required) {
            throw new IllegalArgumentException("RandomRange policy " + policy + " conflicts with authored legacyIsDecimals="
                    + range.legacyIsDecimals() + " on profile " + profile + "; required " + required);
        }
        if (policy == FxRangePolicy.LEGACY_FLOAT_DECIMALS) {
            float lo = Math.min(range.min(), range.max());
            float hi = Math.max(range.min(), range.max());
            if (lo == hi) return hi;
            return lo + random01 * (hi - lo);
        }
        if (policy == FxRangePolicy.LEGACY_INTEGER_TRUNCATED) {
            float lo = Math.min(range.min(), range.max());
            float hi = Math.max(range.min(), range.max());
            if (lo == hi) return hi;
            int value = (int) (lo + random01 * (hi + 1.0f - lo));
            return value;
        }
        double lo = Math.min((double) range.min(), (double) range.max());
        double hi = Math.max((double) range.min(), (double) range.max());
        if (lo == hi) return hi;
        return lo + (double) random01 * (hi - lo);
    }

    /**
     * Stable random curve output for a caller-supplied coefficient in [0,1). Photon 1.20
     * RandomCurve always uses min(y0,y1) + u*abs(y1-y0); Photon 2.2.12 default envelope=false
     * uses y0 + u*(y1-y0). Equal curves return without consuming randomness. When both curves
     * carry identical lower/upper bounds (the real single-RandomCurve layout) mixing happens on
     * normalized y before the one mapping, matching the jar operation order. If fx.api supplies
     * two different bound pairs, each curve is mapped first and the mapped values are mixed by
     * the same rule; that unequal-bounds case is an extension without authored resource use.
     */
    public float evalRandomCurve(FxCurve first, FxCurve second, float t, float random01) {
        if (first == null || second == null) throw new NullPointerException("curve");
        boolean sameBounds = first.lower() == second.lower() && first.upper() == second.upper();
        if (sameBounds) {
            float y0 = sampleNormalized(first, t);
            float y1 = sampleNormalized(second, t);
            float y;
            if (profile == FxMathProfile.LEGACY_1_20_1) {
                y = y0 == y1 ? y0 : Math.min(y0, y1) + random01 * Math.abs(y0 - y1);
            } else {
                y = y0 == y1 ? y0 : y0 + random01 * (y1 - y0);
            }
            float lower = first.lower();
            float upper = first.upper();
            return lower + (upper - lower) * y;
        }
        float v0 = evalCurve(first, t);
        float v1 = evalCurve(second, t);
        if (profile == FxMathProfile.LEGACY_1_20_1) {
            return v0 == v1 ? v0 : Math.min(v0, v1) + random01 * Math.abs(v0 - v1);
        }
        return v0 == v1 ? v0 : v0 + random01 * (v1 - v0);
    }
}
