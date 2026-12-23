package com.xlxyvergil.tcclib.fx.contract.shard.fxrender;

/**
 * Pure-CPU calibration model of the real Photon 1.1.17 {@code PER_EMITTER} Bloom transfer, used
 * ONLY by the 1.20.1 legacy branch of the render backend and by CPU regression tests. It is not
 * used by the 1.21.1 {@code GLOBAL_POST} path, whose generic multi-mip pipeline stays unchanged.
 *
 * <p>Every constant below was read from the ACTUAL mapped Photon 1.1.17 jar used by the legacy run
 * (resource-identity logs and javap dumps under the C3b bloom-calibration evidence), not from the
 * local {@code _ref} checkout:</p>
 * <ul>
 *   <li>Three progressively half/quarter/eighth resolution separable Gaussian stages. The three
 *       radii passed as the blur sigma/tap count are 3, 5 and 7 destination pixels. The real loop
 *       visits taps {@code 1..Radius-1}, so the reach is {@code Radius-1}; the centre weight plus
 *       both sides of every visited tap are normalised to sum 1 by the shader itself.</li>
 *   <li>The final resolve combines the three finished stages with authored factors 1.0, 0.8, 0.6
 *       mixed against their mirror {@code 1.2 - factor} by the {@code BloomRadius} uniform, which
 *       the real renderer sets to 1.0; the result is multiplied by {@code BloomIntensive}, whose
 *       shader default is 1.7 and which is never overwritten by the mod code.</li>
 *   <li>The weighted sum is compressed by the real resolve shader's luminance-aware Reinhard
 *       variant before being added to the background; there is no threshold, exposure or HDR
 *       intermediate on this legacy path (all intermediate targets are RGBA8).</li>
 * </ul>
 *
 * <p>The GLSL helpers in {@code fx_per_emitter_blur.fsh} and {@code fx_per_emitter_resolve.fsh}
 * are this project's own independent implementation of the same observed arithmetic.</p>
 */
final class FxLegacyBloomModel {

    private FxLegacyBloomModel() {
    }

    /** Number of blurred source scales in the legacy per-emitter chain. */
    static final int LEVELS = 3;

    /** Gaussian sigma AND tap bound passed per level (blur taps are 1..radii[level]-1). */
    static final int[] RADII = {3, 5, 7};

    /** Output size divisors of full framebuffer width/height for each finished blur stage. */
    static final int[] DIVISORS = {2, 4, 8};

    /** BloomIntensive shader default; the mod never writes this uniform. */
    static final float INTENSIVE = 1.7f;

    /** BloomRadius uniform value explicitly written by the renderer before the resolve. */
    static final float BLOOM_RADIUS = 1.0f;

    /** Authored per-stage factors passed to the mirror mix in the resolve shader. */
    static final float[] AUTHORED_FACTORS = {1.0f, 0.8f, 0.6f};

    /** Mirror pivot used by the resolve shader: mirror(f) = 1.2 - f. */
    static final float MIRROR_PIVOT = 1.2f;

    /** Luminance weights of the resolve tone curve. */
    static final float LUMA_R = 0.2126f;
    static final float LUMA_G = 0.7152f;
    static final float LUMA_B = 0.0722f;

    /** Legacy intermediates are plain RGBA8; the calibrated legacy branch ignores generic HDR/mip keys. */
    static final boolean HDR = false;

    static int levelWidth(int framebufferWidth, int level) {
        return Math.max(1, framebufferWidth / DIVISORS[level]);
    }

    static int levelHeight(int framebufferHeight, int level) {
        return Math.max(1, framebufferHeight / DIVISORS[level]);
    }

    /** Highest bilateral tap index actually visited for a level (Radius-1). */
    static int tapReach(int level) {
        return RADII[level] - 1;
    }

    /** Unnormalised one-sided Gaussian weight exp(-x^2/(2*sigma^2)); the pdf prefactor cancels in the normalised sum. */
    static float gaussianTap(int x, float sigma) {
        float d = x / sigma;
        return (float) Math.exp(-0.5 * d * d);
    }

    /**
     * Centre and one-sided normalised weights of one separable pass: index 0 is the centre, index i
     * is the shared weight of the +i and -i taps. The full kernel sum (centre + 2*sum(oneSided)) is 1.
     */
    static float[] levelWeights(int level) {
        int reach = tapReach(level);
        float sigma = RADII[level];
        float[] w = new float[reach + 1];
        double sum = gaussianTap(0, sigma);
        w[0] = gaussianTap(0, sigma);
        for (int i = 1; i <= reach; i++) {
            w[i] = gaussianTap(i, sigma);
            sum += 2.0 * w[i];
        }
        for (int i = 0; i <= reach; i++) {
            w[i] = (float) (w[i] / sum);
        }
        return w;
    }

    /** Mirror-mix gain of one stage at the legacy BloomRadius. */
    static float stageShape(int level) {
        float authored = AUTHORED_FACTORS[level];
        float mirror = MIRROR_PIVOT - authored;
        return authored + (mirror - authored) * BLOOM_RADIUS;
    }

    /** Final multiplier of a finished stage in the pre-tonemap sum (shape gain times intensive). */
    static float stageGain(int level) {
        return stageShape(level) * INTENSIVE;
    }

    /** Sum of all stage gains: total energy multiplier of a constant emission field before tone compression. */
    static float totalGain() {
        float s = 0f;
        for (int i = 0; i < LEVELS; i++) s += stageGain(i);
        return s;
    }

    /**
     * Independent implementation of the legacy resolve's tone curve on the combined blur signal.
     * Returns the additive RGB contribution (before the final RGBA8 clamp of the main target).
     */
    static float[] resolveRgb(float signalR, float signalG, float signalB) {
        float[] out = new float[3];
        float[] c = {Math.max(0f, signalR), Math.max(0f, signalG), Math.max(0f, signalB)};
        float luma = c[0] * LUMA_R + c[1] * LUMA_G + c[2] * LUMA_B;
        for (int i = 0; i < 3; i++) {
            float saturated = c[i] / (c[i] + 1f);
            float preserved = c[i] / (luma + 1f);
            out[i] = preserved + (saturated - preserved) * saturated;
        }
        return out;
    }

    /** Full CPU resolve for three finished stage RGB colours (each sampled at the same output uv). */
    static float[] resolve(float[] nearRgb, float[] midRgb, float[] farRgb) {
        float[] r = new float[3];
        float[] g = new float[3];
        for (int ch = 0; ch < 3; ch++) {
            r[ch] = stageGain(0) * nearRgb[ch] + stageGain(1) * midRgb[ch] + stageGain(2) * farRgb[ch];
        }
        return resolveRgb(r[0], r[1], r[2]);
    }

    /**
     * Equivalent standard deviation, in full-resolution pixels, of one finished stage's combined
     * horizontal + vertical kernel (variance adds across the two passes; destination pixels of a
     * stage span DIVISORS[level] full-resolution pixels).
     */
    static double fullResSigma(int level) {
        float[] w = levelWeights(level);
        double var = 0.0;
        for (int i = 1; i < w.length; i++) var += 2.0 * i * i * w[i];
        // Each pass blurs one destination pixel of this level; the second pass doubles the variance
        // and one destination pixel spans DIVISORS[level] full-resolution pixels.
        double perPass = Math.sqrt(var) * DIVISORS[level];
        return perPass * Math.sqrt(2.0);
    }
}
