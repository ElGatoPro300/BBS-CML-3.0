#version 330
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <bbs:bbs_color_adjustments.glsl>
#moj_import <bbs:bbs_surface_color.glsl>
#moj_import <bbs:bbs_color_mask.glsl>

uniform sampler2D Sampler0;




in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;
out vec4 fragColor;

void main()
{
    vec4 source = texture(Sampler0, texCoord0);
    if (source.a < 0.1) discard;
    vec4 emission = bbsApplyColorMask(source) * vertexColor * ColorModulator;
    float visibility = 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    fragColor = vec4(emission.rgb * emission.a * visibility, emission.a * visibility);
}
