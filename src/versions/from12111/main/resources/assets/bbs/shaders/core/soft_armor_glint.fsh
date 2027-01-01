#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:globals.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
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
    vec4 faded = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance,
        FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, vec4(0.0));
    fragColor = vec4(faded.rgb * GlintAlpha, color.a);
}
