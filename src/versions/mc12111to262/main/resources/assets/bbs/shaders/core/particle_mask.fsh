#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <bbs:bbs_color_adjustments.glsl>
#moj_import <bbs:bbs_surface_color.glsl>
#moj_import <bbs:bbs_color_mask.glsl>

uniform sampler2D Sampler0;
/* 1 while a glow or a luminous paint is drawn: the colour comes from the CPU and the masks of the effect only give its weight */
uniform int bbsParticleRedraw;
/* In the draws that go over what a shader pack drew. 1: it does not paint, it multiplies the pixel of the pack by how much the effects
 * change the colour of the particle (blend: destination colour times this colour), so the light, the fog and the tone of the pack stay.
 * 2: it adds what the multiplication cannot reach (brightening a dark texel), blend one plus one */
uniform int bbsParticlePost;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec2 texCoord0;
in vec4 particleColor;
in vec4 lightMapColor;

out vec4 fragColor;

/* The effects of the form on a colour, as bbsApplyEffects runs them, except for the brightness of a grade: a negative one is kept, a
 * positive one is left out when lift is 0, because it is added as light on its own (see below) instead of being multiplied */
vec3 particleEffects(vec3 rgb, float lift)
{
    for (int i = 0; i < BBS_FX; i++)
    {
        if (i >= bbsFxCount) break;

        vec4 value = bbsFxValue[i];
        vec3 result;

        if (bbsFxKind[i] == 0)
        {
            result = bbsFxMode[i] == 1 ? rgb + value.rgb * value.a
                : bbsFxMode[i] == 2 ? mix(rgb, value.rgb, value.a)
                : rgb * mix(vec3(1.0), value.rgb, value.a);
        }
        else if (bbsFxKind[i] == 1)
        {
            vec4 grade = value;

            grade.x = lift > 0.0 ? value.x : min(value.x, 0.0);
            result = bbsAdjustColor(rgb, grade);
        }
        else
        {
            float strength = clamp(value.a, -1.0, 1.0);

            result = strength >= 0.0 ? mix(rgb, value.rgb, strength) : rgb * (1.0 + strength) * mix(vec3(1.0), value.rgb, -strength);
        }

        rgb = mix(rgb, result, bbsFxWeight(i));
    }

    return rgb;
}

/* The light that the contrast of a grade puts above white: a contrast over 1 pushes a light colour past 1 and the clamp of the effect
 * cuts it, so a white sprite (which a pack draws darker than it is) would not stay white. What was cut is added as light; the multiplication
 * has already done the rest. It is worked out on the colour of the particle, before the other effects. */
vec3 particleOverflow(vec3 rgb, vec4 grade)
{
    if (grade.y <= 1.0)
    {
        return vec3(0.0);
    }

    vec3 shifted = bbsShiftHue(rgb, grade.z);
    float gray = dot(shifted, vec3(0.2126, 0.7152, 0.0722));
    vec3 base = mix(vec3(gray), shifted, grade.w);
    vec3 pushed = (base - 0.5) * grade.y + 0.5;

    return max(pushed - 1.0, vec3(0.0));
}

/* The light that the grades add to a fragment, by the weight of their masks: their positive brightness and what their contrast puts above
 * white. The brightness does not depend on the colour of the particle: a pack draws a white sprite darker than it is, and a brightness
 * measured against the white of the sprite would add nothing. The effects run in the order of the stack, so a tint or a paint after a grade
 * changes the light of that grade too: it is what is left of it after them */
vec3 particleLight(vec3 rgb)
{
    vec3 light = vec3(0.0);

    for (int i = 0; i < BBS_FX; i++)
    {
        if (i >= bbsFxCount) break;

        vec4 value = bbsFxValue[i];
        vec3 kept = vec3(1.0);

        if (bbsFxKind[i] == 1)
        {
            light += (vec3(max(value.x, 0.0)) + particleOverflow(rgb, value)) * bbsFxWeight(i);

            continue;
        }

        if (bbsFxKind[i] == 0)
        {
            kept = bbsFxMode[i] == 1 ? vec3(1.0)
                : bbsFxMode[i] == 2 ? vec3(1.0 - value.a)
                : mix(vec3(1.0), value.rgb, value.a);
        }
        else
        {
            float strength = clamp(value.a, -1.0, 1.0);

            kept = strength >= 0.0 ? vec3(1.0 - strength) : (1.0 + strength) * mix(vec3(1.0), value.rgb, -strength);
        }

        light *= mix(vec3(1.0), kept, bbsFxWeight(i));
    }

    return light;
}

void main()
{
    vec4 texel = texture(Sampler0, texCoord0);
    vec4 color = texel * particleColor;

    if (bbsParticleRedraw != 0)
    {
        if (bbsFxCount > 0)
        {
            color.a *= bbsFxWeight(0);
        }
    }
    else if (bbsParticlePost != 0)
    {
        if (texel.a < 0.1 || color.a <= 0.0)
        {
            discard;
        }

        /* The factor of each channel is what the effects did to it; a texel too dark to tell it is left as the pack drew it */
        vec3 effect = particleEffects(color.rgb, 0.0);
        vec3 factor = clamp(effect / max(color.rgb, vec3(0.02)), 0.0, 4.0);

        factor = mix(vec3(1.0), factor, step(vec3(0.02), color.rgb));

        if (bbsParticlePost == 2)
        {
            fragColor = vec4((max(effect - color.rgb * factor, vec3(0.0)) + particleLight(color.rgb)) * color.a, 1.0);

            return;
        }

        fragColor = vec4(mix(vec3(1.0), factor, color.a), 1.0);

        return;
    }
    else
    {
        color = bbsApplyEffects(color);
    }

    if (texel.a < 0.1 || color.a <= 0.0)
    {
        discard;
    }

    color *= lightMapColor * ColorModulator;

    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
