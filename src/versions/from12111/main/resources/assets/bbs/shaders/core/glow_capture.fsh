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
out vec4 fragColor;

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
    /* What is not seen gives no light, and must not cover the glows behind it */
    if (emission.a <= 0.0) discard;
    float visibility = 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    fragColor = vec4(emission.rgb * emission.a * visibility, emission.a * visibility);
}
