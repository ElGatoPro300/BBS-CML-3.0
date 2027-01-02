#version 330
#extension GL_ARB_separate_shader_objects : require

#ifndef IS_GUI
#include <minecraft:fog.glsl>
#endif

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

#ifndef IS_GUI
layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
#endif

layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

/* The text of the game without its limit on the alpha, that would cut the edge of a soft shadow */
void main()
{
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;

    if (color.a <= 0.004)
    {
        discard;
    }

#ifdef IS_GUI
    fragColor = color;
#else
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
#endif
}
