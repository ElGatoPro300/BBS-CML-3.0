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
/* 1 in the draw that goes over what a shader pack drew: it does not paint, it multiplies the pixel of the pack by how much the effects
 * change the colour of the particle (blend: destination colour times this colour), so the light, the fog and the tone of the pack stay */
uniform int bbsParticlePost;

in float vertexDistance;
in vec2 texCoord0;
in vec4 particleColor;
in vec4 lightMapColor;

out vec4 fragColor;

void main()
{
    vec4 color = texture(Sampler0, texCoord0) * particleColor;

    if (bbsParticleRedraw != 0)
    {
        if (bbsFxCount > 0)
        {
            color.a *= bbsFxWeight(0);
        }
    }
    else if (bbsParticlePost != 0)
    {
        if (color.a < 0.1)
        {
            discard;
        }

        /* The factor of each channel is what the effects did to it; a texel too dark to tell it is left as the pack drew it */
        vec3 effect = bbsApplyEffects(color).rgb;
        vec3 factor = clamp(effect / max(color.rgb, vec3(0.02)), 0.0, 4.0);

        factor = mix(vec3(1.0), factor, step(vec3(0.02), color.rgb));
        fragColor = vec4(mix(vec3(1.0), factor, color.a), 1.0);

        return;
    }
    else
    {
        color = bbsApplyEffects(color);
    }

    if (color.a < 0.1)
    {
        discard;
    }

    color *= lightMapColor * ColorModulator;

    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
