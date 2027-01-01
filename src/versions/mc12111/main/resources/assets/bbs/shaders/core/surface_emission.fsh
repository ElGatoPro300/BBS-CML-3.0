#version 330
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <bbs:bbs_color_adjustments.glsl>
#moj_import <bbs:bbs_surface_color.glsl>
#moj_import <bbs:bbs_color_mask.glsl>
#moj_import <bbs:bbs_body_mask.glsl>

uniform sampler2D Sampler0;
uniform int UseMask;
in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;
layout(location = 0) out vec4 fragColor;
/* The second attachment of a framebuffer form (see FramebufferEmission): what the luminous paint or the glow adds, premultiplied by its strength (half-float, so it can hold a color brighter than 1). Only written when a form is filled with it */
layout(location = 1) out vec4 emissionColor;

void main()
{
    float shown = bbsBodyMaskShown(UseMask);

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
