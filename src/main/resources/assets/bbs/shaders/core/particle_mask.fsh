#version 150

#moj_import <fog.glsl>
#moj_import <bbs:bbs_color_adjustments.glsl>
#moj_import <bbs:bbs_surface_color.glsl>
#moj_import <bbs:bbs_color_mask.glsl>

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec2 texCoord0;
in vec4 particleColor;
in vec4 lightMapColor;

out vec4 fragColor;

void main()
{
    /* The colour effects of the form (tint, paint, grade), each one restricted by its masks, run here on the colour of the particle,
     * before the light: the mask is read at the fragment, so it makes a gradient across the sprite */
    vec4 color = bbsApplyEffects(texture(Sampler0, texCoord0) * particleColor);

    if (color.a < 0.1)
    {
        discard;
    }

    color *= lightMapColor * ColorModulator;

    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
