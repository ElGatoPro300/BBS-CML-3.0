#version 150

#moj_import <fog.glsl>

/* The enchantment glint, drawn only where the armor texture is not transparent. */
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec4 ColorModulator;
uniform float GlintAlpha;
uniform float FogStart;
uniform float FogEnd;

in float vertexDistance;
in vec2 glintCoord;
in vec2 maskCoord;

out vec4 fragColor;

void main()
{
    if (texture(Sampler1, maskCoord).a < 0.1)
    {
        discard;
    }

    vec4 color = texture(Sampler0, glintCoord) * ColorModulator;

    if (color.a < 0.1)
    {
        discard;
    }

    float fade = linear_fog_fade(vertexDistance, FogStart, FogEnd) * GlintAlpha;

    fragColor = vec4(color.rgb * fade, color.a);
}
