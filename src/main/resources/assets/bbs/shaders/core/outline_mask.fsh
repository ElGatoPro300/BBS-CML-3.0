#version 330

#moj_import <bbs:bbs_body_mask.glsl>
#moj_import <bbs:depth_convention.glsl>

uniform sampler2D Sampler0;
uniform int UseMask;
/* 1 when the contour has an opacity of its own (its output layer): what is captured is in the silhouette whatever alpha its vertices have */
uniform float SolidAlpha;
uniform vec4 OutlineColor;
uniform vec4 OutlineStyle;
uniform float DepthSampleRadius;
/* The second one is the opacity of the lines between the cubes (see the vertex shader) */
uniform vec3 OutlineCube;

in vec2 uv;
in float alpha;
in float viewZ;
flat in float cube;

/* The third one is only drawn into when an outline of the view goes around the cubes */
out vec4 fragColor[3];

/* Three steps of the depth buffer: two layers of a skin on the same plane (a sleeve and a jacket) would mix their marks */
const float CUBE_DEPTH = 3.0 / 16777215.0;

void main()
{
    if (bbsBodyMaskShown(UseMask) <= 0.0)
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
