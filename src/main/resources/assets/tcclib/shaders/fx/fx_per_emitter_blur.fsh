#version 150
// TCCLib fx-render own separable Gaussian used ONLY by the calibrated 1.20.1 per-emitter Bloom
// stages. uStep is one destination texel along the active axis in uv space; uSigma is the stage
// radius in destination pixels; taps 1..uReach are visited on both sides plus the centre tap.
// The exponential is normalised by the full discrete weight sum, so a constant signal is preserved.
uniform sampler2D uSource;
uniform vec2 uStep;
uniform float uSigma;
uniform int uReach;
in vec2 vUv;
out vec4 fragColor;

void main() {
    vec3 centre = texture(uSource, vUv).rgb;
    float weightSum = 1.0;
    vec3 sum = centre;
    float invTwoSigmaSq = 0.5 / (uSigma * uSigma);
    for (int tap = 1; tap <= uReach; tap++) {
        float offset = float(tap);
        float w = exp(-(offset * offset) * invTwoSigmaSq);
        vec2 delta = uStep * offset;
        sum += (texture(uSource, vUv + delta).rgb + texture(uSource, vUv - delta).rgb) * w;
        weightSum += 2.0 * w;
    }
    fragColor = vec4(sum / weightSum, 1.0);
}
