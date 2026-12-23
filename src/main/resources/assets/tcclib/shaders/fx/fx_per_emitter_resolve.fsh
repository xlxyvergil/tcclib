#version 150
// TCCLib fx-render own resolve for the calibrated 1.20.1 per-emitter Bloom only (never the modern
// global post chain). Three finished RGBA8 stages are weighted, scaled and tone-compressed; the
// result is the RGB that the additive composite pass contributes on top of the already drawn frame.
uniform sampler2D uNear;
uniform sampler2D uMid;
uniform sampler2D uFar;
uniform float uIntensive;
uniform float uRadius;
in vec2 vUv;
out vec4 fragColor;

float mirroredFactor(float authored, float radius) {
    float opposite = 1.2 - authored;
    return mix(authored, opposite, radius);
}

// Luminance-preserving Reinhard-style shoulder: bright signals roll off toward their channel
// saturation while dark signals retain almost all of their linear value.
vec3 shoulder(vec3 c) {
    float peak = dot(c, vec3(0.2126, 0.7152, 0.0722));
    vec3 pressed = c / (c + vec3(1.0));
    vec3 kept = c / (peak + 1.0);
    return kept + (pressed - kept) * pressed;
}

void main() {
    vec3 weighted = mirroredFactor(1.0, uRadius) * texture(uNear, vUv).rgb
                  + mirroredFactor(0.8, uRadius) * texture(uMid, vUv).rgb
                  + mirroredFactor(0.6, uRadius) * texture(uFar, vUv).rgb;
    fragColor = vec4(shoulder(weighted * uIntensive), 0.0);
}
