#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bbs:bbs_body_mask.glsl>
#include <bbs:bbs_outline_mask.glsl>
#include <bbs:depth_convention.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 uv;
layout(location = 1) in float alpha;
layout(location = 2) in float viewZ;
layout(location = 3) flat in float cube;

/* The third one is only drawn into when an outline of the view goes around the cubes */
layout(location = 0) out vec4 fragColor[3];

/* Three steps of the depth buffer: two layers of a skin on the same plane (a sleeve and a jacket) would mix their marks */
const float CUBE_DEPTH = 3.0 / 16777215.0;

void main()
{
    if (bbsBodyMaskShown(UseMask, MaskedOpacity) <= 0.0)
    {
        discard;
    }

    /* Evaluate derivatives before alpha discard. Account for a half-pixel TAA
       sampling footprint per axis; preserve visibility of the same
       sloping surface without a distance-dependent constant depth allowance. */
    float depthAllowance = DepthSampleRadius * fwidth(gl_FragCoord.z);
    float solid = SolidAlpha > 0.5 ? 1.0 : alpha;

    if (texture(Sampler0, uv).a < 0.1 || solid <= 0.0)
    {
        discard;
    }

    vec4 style = OutlineStyle;

    if (viewZ > 1.0)
    {
        float distScale = min(1.0, 4.0 / max(1.0, viewZ));
        style.y = max(1.0, style.y * distScale);
    }

    /* What is outlined is almost gone under a tenth of its opacity: the outline goes with it, and not all at once */
    fragColor[0] = vec4(OutlineColor.rgb, OutlineColor.a * min(1.0, solid * 10.0));
    fragColor[1] = style;
    fragColor[2] = vec4(0.0);

    float cubeDepth = 0.0;

    if (cube > 0.5)
    {
        /* The target holds two bytes of the mark; what has one goes over what has none on the same surface */
        float mark = mod(cube - 1.0, 65535.0) + 1.0;

        fragColor[2] = vec4(mod(mark, 256.0) / 255.0, floor(mark / 256.0) / 255.0, OutlineCube.y, 1.0);
        cubeDepth = (1.0 + mod(mark, 7.0)) * CUBE_DEPTH;
    }

    gl_FragDepth = depthTowardCamera(gl_FragCoord.z, depthAllowance + cubeDepth);
}
