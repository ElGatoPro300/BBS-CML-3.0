#version 150

#moj_import <fog.glsl>

/* The enchantment glint, drawn only where the texture of the model is not transparent. */
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec4 ColorModulator;
uniform float GlintAlpha;
uniform float Darkness;
uniform int Mapping;
uniform mat4 TextureMat;
uniform float FogStart;
uniform float FogEnd;

in float vertexDistance;
in vec2 glintCoord;
in vec2 maskCoord;
in vec3 formPosition;
in vec3 formNormal;
in vec4 lightColor;

out vec4 fragColor;

/* One block of the form is two units of the UV of the glint, so with the scale of the entity glint (0.16) one repeat of the
 * image covers about three blocks: bands that cross a whole body instead of the blotch each face of a skin gets in vanilla */
const float UV_PER_BLOCK = 2.0;

vec4 sampleGlint(vec2 plane)
{
    return texture(Sampler0, (TextureMat * vec4(plane * UV_PER_BLOCK, 0.0, 1.0)).xy);
}

void main()
{
    if (texture(Sampler1, maskCoord).a < 0.1)
    {
        discard;
    }

    vec4 color;

    if (Mapping == 1)
    {
        /* Three projections blended by the normal, so no face of the form is stretched */
        vec3 weights = pow(abs(normalize(formNormal)), vec3(4.0));

        weights /= weights.x + weights.y + weights.z;
        color = sampleGlint(formPosition.yz) * weights.x + sampleGlint(formPosition.xz) * weights.y + sampleGlint(formPosition.xy) * weights.z;
    }
    else
    {
        color = texture(Sampler0, glintCoord);
    }

    color *= ColorModulator;

    if (color.a < 0.1)
    {
        discard;
    }

    float fade = linear_fog_fade(vertexDistance, FogStart, FogEnd) * GlintAlpha;
    vec3 light = mix(lightColor.rgb, vec3(1.0), Darkness);

    fragColor = vec4(color.rgb * fade * light, color.a);
}
