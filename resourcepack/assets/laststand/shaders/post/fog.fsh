#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

uniform sampler2D InSampler;
uniform sampler2D MainDepthSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 MainDepthSize;
};

layout(std140) uniform FogConfig {
    vec4 FogColor;
    float FogStart;
    float FogEnd;
    float Density;
};

// 26.2+ uses reversed depth: 1.0 is the near plane and 0.0 is the far plane/sky.
// The camera far plane is max(renderDistance * 4, cloudRange * 16); 768 is the default
// 12-chunk render distance. Linearizing with that value gives a stable world-space
// falloff at the default distance; the curve is conservative if the far plane differs.
const float CAMERA_NEAR = 0.05;
const float CAMERA_FAR = 768.0;

float linearizeReversedDepth(float raw) {
    return CAMERA_NEAR * CAMERA_FAR / (CAMERA_NEAR + raw * (CAMERA_FAR - CAMERA_NEAR));
}

void main() {
    vec4 scene = texture(InSampler, texCoord);
    float rawDepth = texture(MainDepthSampler, texCoord).r;
    float depthDistance = linearizeReversedDepth(rawDepth);
    float fog = smoothstep(FogStart, FogEnd, depthDistance) * Density;
    // Slowly breathe the haze; GameTime cycles 0..1 over a Minecraft day.
    fog *= 0.985 + 0.015 * sin(Globals.GameTime * 6.28318530718);
    // Sub-1/255 dither keeps the smooth gradient from banding. It also keeps the
    // auto-provided MainDepthSize sampler-size uniform active.
    vec2 depthTexel = 1.0 / MainDepthSize;
    float dither = fract(sin(dot(gl_FragCoord.xy + depthTexel * Globals.GameTime,
            vec2(12.9898, 78.233))) * 43758.5453);
    fog = clamp(fog + (dither - 0.5) / 255.0, 0.0, 1.0);
    fragColor = vec4(mix(scene.rgb, FogColor.rgb, fog), 1.0);
}
