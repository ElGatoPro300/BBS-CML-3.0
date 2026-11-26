#version 150

#moj_import <fog.glsl>
#moj_import <bbs:bbs_color_adjustments.glsl>
#moj_import <bbs:bbs_surface_color.glsl>
#moj_import <bbs:bbs_color_mask.glsl>

uniform sampler2D Sampler0;
/* The silhouette of the body (the alpha is set where it covers the pixel), by the screen coordinate, when the outline of a translucent form is drawn through the color effects: the
   fragments it covers are discarded, as the own program of the outline does */
uniform sampler2D Sampler3;
uniform int UseBodyMask;
/* The emission pass of a framebuffer form: 1 draws the color of the albedo with the emission of its specular texture (Sampler4, the alpha of the LabPBR format) as alpha */
uniform sampler2D Sampler4;
uniform int EmissionMode;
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

out vec4 fragColor;

void main()
{
    if (UseBodyMask != 0 && texelFetch(Sampler3, ivec2(gl_FragCoord.xy), 0).a > 0.01)
    {
        discard;
    }

    if (EmissionMode != 0)
    {
        vec4 albedo = texture(Sampler0, texCoord0);

        if (albedo.a < 0.1)
        {
            discard;
        }

        /* The luminous paint and the luminous outline: the flat color of the vertices, its alpha the strength (the vertices are not lit while a framebuffer form is filled) */
        if (EmissionMode == 2)
        {
            fragColor = vertexColor;

            return;
        }

        /* The glow: the color of the albedo times the tint of the glow, its alpha the strength */
        if (EmissionMode == 3)
        {
            fragColor = vec4(albedo.rgb * vertexColor.rgb, vertexColor.a);

            return;
        }

        /* LabPBR: 0 to 254 is the emission, 255 means none */
        float emission = texture(Sampler4, texCoord0).a;

        fragColor = vec4(albedo.rgb, emission < 1.0 ? emission : 0.0);

        return;
    }

    vec4 color = bbsApplyColorMask(texture(Sampler0, texCoord0));

    if (color.a < 0.1)
    {
        discard;
    }

    color *= vertexColor * ColorModulator;
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    color *= lightMapColor;

    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
