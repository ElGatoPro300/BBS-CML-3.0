#version 150
#moj_import <fog.glsl>
#moj_import <bbs:bbs_color_adjustments.glsl>
#moj_import <bbs:bbs_surface_color.glsl>
#moj_import <bbs:bbs_color_mask.glsl>

uniform sampler2D Sampler0;
/* The silhouette of the body of a mob, by the screen coordinate: the outline of a mob is discarded where the body is (see outline_geometry.fsh) */
uniform sampler2D Sampler3;
uniform int UseMask;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
in float vertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;
out vec4 fragColor;

void main()
{
    if (UseMask != 0 && texelFetch(Sampler3, ivec2(gl_FragCoord.xy), 0).a > 0.01) discard;
    vec4 source = texture(Sampler0, texCoord0);
    if (source.a < 0.1) discard;
    vec4 emission = bbsApplyColorMask(source) * vertexColor * ColorModulator;
    float visibility = FogEnd > FogStart ? 1.0 - smoothstep(FogStart, FogEnd, vertexDistance) : float(vertexDistance <= FogEnd);
    fragColor = vec4(emission.rgb * emission.a * visibility, emission.a * visibility);
}
