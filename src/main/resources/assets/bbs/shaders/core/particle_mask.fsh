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
/* 1 while a glow or a luminous paint is drawn: the colour comes from the CPU and the masks of the effect only give its weight */
uniform int bbsParticleRedraw;
/* 1 in the draw that goes over what a shader pack drew: only the part a mask reaches is drawn, so the rest keeps the light of the pack */
uniform int bbsParticlePost;

in float vertexDistance;
in vec2 texCoord0;
in vec4 particleColor;
in vec4 lightMapColor;

out vec4 fragColor;

void main()
{
    /* The colour effects of the form (tint, paint, grade), each one restricted by its masks, run here on the colour of the particle,
     * before the light: the mask is read at the fragment, so it makes a gradient across the sprite */
    vec4 color = texture(Sampler0, texCoord0) * particleColor;

    if (bbsParticleRedraw != 0)
    {
        if (bbsFxCount > 0)
        {
            color.a *= bbsFxWeight(0);
        }
    }
    else
    {
        color = bbsApplyEffects(color);
    }

    if (color.a < 0.1)
    {
        discard;
    }

    if (bbsParticlePost != 0 && bbsParticleRedraw == 0)
    {
        /* The most any effect that has a mask takes of this fragment: where no mask reaches, nothing is drawn over the pack */
        float cover = 0.0;

        for (int i = 0; i < BBS_FX; i++)
        {
            if (i >= bbsFxCount) break;

            if (bbsFxMasks[i] > 0)
            {
                cover = max(cover, bbsFxWeight(i));
            }
        }

        color.a *= cover;
    }

    color *= lightMapColor * ColorModulator;

    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
