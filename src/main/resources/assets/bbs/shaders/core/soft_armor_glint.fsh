#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:globals.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec2 glintCoord;
layout(location = 3) in vec2 maskCoord;

layout(location = 0) out vec4 fragColor;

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
