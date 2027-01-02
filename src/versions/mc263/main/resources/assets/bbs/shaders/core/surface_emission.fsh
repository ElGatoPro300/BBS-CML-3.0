#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <bbs:bbs_color_adjustments.glsl>
#include <bbs:bbs_surface_color.glsl>
#include <bbs:bbs_color_mask.glsl>
#include <bbs:bbs_body_mask.glsl>

uniform sampler2D Sampler0;

layout(location = 1) in float sphericalVertexDistance;
layout(location = 2) in float cylindricalVertexDistance;
layout(location = 3) in vec4 vertexColor;
layout(location = 4) in vec2 texCoord0;
layout(location = 0) out vec4 fragColor;
layout(location = 1) out vec4 emissionColor;

void main()
{
    float shown = bbsBodyMaskShown(UseMask, MaskedOpacity);

    if (shown <= 0.0)
    {
        discard;
    }
    vec4 source = texture(Sampler0, texCoord0);
    if (source.a < 0.1) discard;
    vec4 emission = bbsApplyColorMask(source) * vertexColor * ColorModulator;
    emission.a *= shown;
    float visibility = 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    fragColor = vec4(emission.rgb, emission.a * visibility);

    float strength = clamp(emission.a * visibility, 0.0, 1.0);

    /* No upper limit on the color: the attachment is half-float, so a glow past 1 blooms past 1 as it does outside the buffer (the limit of the half-float keeps it finite) */
    emissionColor = vec4(clamp(emission.rgb, 0.0, 65504.0) * strength, strength);
}
