#version 150
// TCCLib fx-render own bright-pass with soft knee for the GLOBAL_POST control model.
uniform sampler2D uSrc;
uniform float uExposure;
uniform float uThreshold;
uniform float uSoftKnee;
in vec2 vUv;
out vec4 fragColor;
void main() {
    vec3 c = texture(uSrc, vUv).rgb * uExposure;
    float br = max(c.r, max(c.g, c.b));
    float knee = max(uSoftKnee, 1.0e-4);
    float soft = clamp(br - uThreshold + knee, 0.0, 2.0 * knee);
    soft = soft * soft / (4.0 * knee);
    float contrib = max(soft, br - uThreshold) / max(br, 1.0e-4);
    fragColor = vec4(c * max(contrib, 0.0), 1.0);
}
