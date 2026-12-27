#version 150
#moj_import <fog.glsl>
#moj_import <bbs:bbs_color_adjustments.glsl>
#moj_import <bbs:bbs_surface_color.glsl>
#moj_import <bbs:bbs_color_mask.glsl>
#moj_import <bbs:bbs_body_mask.glsl>

uniform sampler2D Sampler0;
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
    float visibility = FogEnd > FogStart ? 1.0 - smoothstep(FogStart, FogEnd, vertexDistance) : float(vertexDistance <= FogEnd);
    fragColor = vec4(emission.rgb * emission.a * visibility, emission.a * visibility);
}
