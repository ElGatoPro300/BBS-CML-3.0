#version 150

#moj_import <bbs:bbs_body_mask.glsl>

uniform sampler2D Sampler0;
uniform int UseMask;
/* 1 when the contour has an opacity of its own (its output layer): what is captured is in the silhouette whatever alpha its vertices have */
uniform float SolidAlpha;
uniform vec4 OutlineColor;
uniform vec4 OutlineStyle;
uniform float DepthSampleRadius;
/* The mark of the cube that is drawn, from 1 (0: it has none), and the opacity of the lines between the cubes */
uniform vec2 OutlineCube;

in vec2 uv;
in float alpha;
in float viewZ;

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
    if (texture(Sampler0, uv).a * (SolidAlpha > 0.5 ? 1.0 : alpha) < 0.1)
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
    fragColor[2] = OutlineCube.x > 0.5 ? vec4(mod(OutlineCube.x, 256.0) / 255.0, floor(OutlineCube.x / 256.0) / 255.0, OutlineCube.y, 1.0) : vec4(0.0);
    gl_FragDepth = max(0.0, gl_FragCoord.z - depthAllowance - mod(OutlineCube.x, 8.0) * CUBE_DEPTH);
}
