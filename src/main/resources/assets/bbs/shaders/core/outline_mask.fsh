#version 330

#moj_import <bbs:depth_convention.glsl>

uniform sampler2D Sampler0;
/* The silhouette of the body, where the shell of an outline (Geometry) is left out, as the color of that outline is (UseMask in outline_geometry.fsh) */
uniform sampler2D Sampler3;
uniform int UseMask;
/* 1 when the contour has an opacity of its own (its output layer): what is captured is in the silhouette whatever alpha its vertices have */
uniform float SolidAlpha;
uniform vec4 OutlineColor;
uniform vec4 OutlineStyle;
uniform float DepthSampleRadius;

in vec2 uv;
in float alpha;
in float viewZ;

out vec4 fragColor[2];

void main()
{
    if (UseMask != 0 && texelFetch(Sampler3, ivec2(gl_FragCoord.xy), 0).a > 0.01)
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
    gl_FragDepth = depthTowardCamera(gl_FragCoord.z, depthAllowance);
}
