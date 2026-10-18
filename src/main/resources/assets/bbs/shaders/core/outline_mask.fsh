#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bbs:depth_convention.glsl>

uniform sampler2D Sampler0;
layout(std140) uniform BBSOutlineMask {
    vec4 OutlineColor;
    vec4 OutlineStyle;
    float DepthSampleRadius;
};

layout(location = 0) in vec2 uv;
layout(location = 1) in float alpha;
layout(location = 2) in float viewZ;

layout(location = 0) out vec4 fragColor[2];

void main()
{
    /* Evaluate derivatives before alpha discard. Account for a half-pixel TAA
       sampling footprint per axis; preserve visibility of the same
       sloping surface without a distance-dependent constant depth allowance. */
    float depthAllowance = DepthSampleRadius * fwidth(gl_FragCoord.z);
    if (texture(Sampler0, uv).a * alpha < 0.1)
    {
        discard;
    }

    vec4 style = OutlineStyle;

    if (viewZ > 1.0)
    {
        float distScale = min(1.0, 4.0 / max(1.0, viewZ));
        style.y = max(1.0, style.y * distScale);
    }

    fragColor[0] = OutlineColor;
    fragColor[1] = style;
    gl_FragDepth = depthTowardCamera(gl_FragCoord.z, depthAllowance);
}
