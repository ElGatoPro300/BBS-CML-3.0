#version 150
#extension GL_ARB_explicit_attrib_location : enable

#moj_import <fog.glsl>
#moj_import <bbs:bbs_color_adjustments.glsl>
#moj_import <bbs:bbs_surface_color.glsl>
#moj_import <bbs:bbs_color_mask.glsl>

uniform sampler2D Sampler0;
/* The silhouette of the body (the alpha is set where it covers the pixel), by the screen coordinate, when the outline of a translucent form is drawn through the color effects: the
   fragments it covers are discarded, as the own program of the outline does */
uniform sampler2D Sampler3;
uniform int UseBodyMask;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec4 overlayColor;
in vec2 texCoord0;
in vec4 normal;

layout(location = 0) out vec4 fragColor;
/* The second attachment of a framebuffer form (see FramebufferEmission): the color of the albedo and, as alpha, the strength of its emission. Where no second attachment is drawn to it is not written */
layout(location = 1) out vec4 emissionColor;
uniform float EmissionStrength;

void main()
{
    if (UseBodyMask != 0 && texelFetch(Sampler3, ivec2(gl_FragCoord.xy), 0).a > 0.01)
    {
        discard;
    }

    vec4 color = bbsApplyColorMask(texture(Sampler0, texCoord0));

    if (color.a < 0.1)
    {
        discard;
    }

    emissionColor = vec4(color.rgb, EmissionStrength);

    color *= vertexColor * ColorModulator;
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    color *= lightMapColor;

    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
