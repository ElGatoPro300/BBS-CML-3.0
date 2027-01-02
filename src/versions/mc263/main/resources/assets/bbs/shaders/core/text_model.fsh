#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <bbs:bbs_color_adjustments.glsl>
#include <bbs:bbs_surface_color.glsl>
#include <bbs:bbs_color_mask.glsl>

uniform sampler2D Sampler0;

layout(location = 1) in float sphericalVertexDistance;
layout(location = 2) in float cylindricalVertexDistance;
layout(location = 3) in vec4 vertexColor;
layout(location = 4) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

void main()
{
    /* The colour effects act on the colour of the glyphs (the texture times the colour of the text), before the light: the glyph texture alone is white, which a grade cannot
       make any whiter or a hue or saturation change, and an outline in a colour would take the effect only through its multiplication */
    vec4 color = bbsApplyColorMask(texture(Sampler0, texCoord0) * vertexColor) * ColorModulator;

    if (color.a <= 0.004)
    {
        discard;
    }

    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
