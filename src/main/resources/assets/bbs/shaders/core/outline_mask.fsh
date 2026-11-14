#version 150

uniform sampler2D Sampler0;
uniform vec4 OutlineColor;
uniform vec4 OutlineStyle;
uniform float DepthSampleRadius;

in vec2 uv;
in float alpha;
in float viewZ;
flat in float exactFace;

out vec4 fragColor[2];

void main()
{
    /* Evaluate derivatives before alpha discard. Account for a half-pixel TAA
       sampling footprint per axis; preserve visibility of the same
       sloping surface without a distance-dependent constant depth allowance. */
    float depthAllowance = DepthSampleRadius * fwidth(gl_FragCoord.z);
    /* The texture cuts the shell of an outline (Geometry) where it is transparent, as it does the color of that outline, except on an exact face */
    float texel = exactFace < 0.5 ? texture(Sampler0, uv).a : 1.0;

    if (texel * alpha < 0.1)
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
    gl_FragDepth = max(0.0, gl_FragCoord.z - depthAllowance);
}
