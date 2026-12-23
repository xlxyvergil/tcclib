package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

import com.xlxyvergil.tcclib.client.fx.api.FxNoise;
import com.xlxyvergil.tcclib.client.fx.api.FxNoiseQuality;

/**
 * Continuous noise field as observed on the real Photon jars.
 *
 * <p>Both the 1.20.1 NoiseSetting path and the 2.2.12 "legacy" noise stamp evaluate the same
 * improved-Perlin field with the generator's seed offset; the scalar sample is</p>
 * <pre>
 *   seed   = (double) (seedMem * 255f)
 *   input  = ((t + 10f * phase) * 100f) * frequency        (float arithmetic, then widened)
 *   value  = (float) PerlinField.noise(dimensions, seed, input)
 * </pre>
 * where dimensions is 2 for NOISE_2D and 3 for NOISE_3D. The complete runtime rows in
 * kernel-noise-legacy.tsv (position/rotation/size offsets at several t, seeds and memory phases)
 * verify the three composition functions below. Remap is disabled on every archived candidate and
 * is not carried by FxNoise; a definition that needs a remap curve is rejected by validation
 * instead of being silently ignored.
 */
final class FxNoiseSampler {

    private FxNoiseSampler() {
    }

    static int dimensions(FxNoiseQuality quality) {
        return quality == FxNoiseQuality.NOISE_3D ? 3 : 2;
    }

    static double perlinSeed(float seedMem) {
        return (double) (seedMem * 255.0f);
    }

    /** Scalar field value for an already frequency-scaled float argument (legacy NoiseSetting.getNoise). */
    static float getNoise(FxNoise spec, float frequency, float seedMem, float argument) {
        float input = argument * frequency;
        return (float) PerlinField.noise(dimensions(spec.quality()), perlinSeed(seedMem), (double) input);
    }

    static float sample(FxNoise spec, float frequency, float seedMem, float t, float phase) {
        float arg = (t + 10.0f * phase) * 100.0f;
        return getNoise(spec, frequency, seedMem, arg);
    }

    /** Position offset vector: evaluated authored position vector component-wise times the field. */
    static float[] position(float ox, float oy, float oz, FxNoise spec, float frequency, float seedMem,
                            float phaseX, float phaseY, float phaseZ, float t) {
        if (ox == 0.0f && oy == 0.0f && oz == 0.0f) return new float[]{0f, 0f, 0f};
        return new float[]{
                ox * sample(spec, frequency, seedMem, t, phaseX),
                oy * sample(spec, frequency, seedMem, t, phaseY),
                oz * sample(spec, frequency, seedMem, t, phaseZ)
        };
    }

    /** Additive size delta applied to every axis before lifetime-size multiplication. */
    static float sizeDelta(float scale, FxNoise spec, float frequency, float seedMem, float phase, float t) {
        if (scale == 0.0f) return 0f;
        return scale * sample(spec, frequency, seedMem, t, phase);
    }

    /** Added X rotation in radians (degree input scaled by the field and by 2*PI/360). */
    static float rotationRadians(float degree, FxNoise spec, float frequency, float seedMem, float phase, float t) {
        if (degree == 0.0f) return 0f;
        return degree * sample(spec, frequency, seedMem, t, phase) * (float) (Math.PI * 2.0d / 360.0d);
    }
}
