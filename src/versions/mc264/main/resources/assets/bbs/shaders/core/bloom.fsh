#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 v_uv;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

layout(std140) uniform BBSPostBloom
{
    vec3 u_params;
    vec3 u_dirtColor;
    vec2 u_dirtSize;
    /* The dirt of the lens, that shines with the same light */
    float u_dirtStrength;
    int u_mode;
    float u_strength;
};

#define u_sampler0 Sampler0
#define u_sampler1 Sampler1
#define u_dirt Sampler2

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);
const float KNEE = 0.5;

vec3 toLinear(vec3 color)
{
    vec3 mag = abs(color);
    vec3 lin = mix(pow((mag + 0.055) / 1.055, vec3(2.4)), mag / 12.92, lessThanEqual(mag, vec3(0.04045)));

    return sign(color) * lin;
}

vec3 toSRGB(vec3 color)
{
    vec3 mag = abs(color);
    vec3 srgb = mix(1.055 * pow(mag, vec3(1.0 / 2.4)) - 0.055, mag * 12.92, lessThanEqual(mag, vec3(0.0031308)));

    return sign(color) * srgb;
}

vec3 prefilterBright(vec3 srgb)
{
    vec3 color = max(toLinear(srgb), 0.0);
    float threshold = toLinear(vec3(max(u_params.y, 0.0))).x;
    float knee = threshold * KNEE + 1.0e-5;
    float brightness = max(color.r, max(color.g, color.b));
    float soft = clamp(brightness - threshold + knee, 0.0, 2.0 * knee);

    soft = soft * soft / (4.0 * knee);

    return color * max(soft, brightness - threshold) / max(brightness, 1.0e-5);
}

vec3 sampleTap(vec2 uv, bool prefilter)
{
    vec3 color = texture(u_sampler0, clamp(uv, vec2(0.001), vec2(0.999))).rgb;

    return prefilter ? prefilterBright(color) : color;
}

vec3 karisGroup(vec3 a, vec3 b, vec3 c, vec3 d, float weight, inout float total)
{
    vec3 avg = (a + b + c + d) * 0.25;
    float scaled = weight / (1.0 + dot(avg, LUMA));

    total += scaled;

    return avg * scaled;
}

/* 13-tap anti-flicker downsample with Karis average on prefilter level */
vec3 downsample13(vec2 uv, bool prefilter)
{
    vec2 texel = 1.0 / vec2(textureSize(u_sampler0, 0));

    vec3 a = sampleTap(uv + texel * vec2(-2.0,  2.0), prefilter);
    vec3 b = sampleTap(uv + texel * vec2( 0.0,  2.0), prefilter);
    vec3 c = sampleTap(uv + texel * vec2( 2.0,  2.0), prefilter);
    vec3 d = sampleTap(uv + texel * vec2(-2.0,  0.0), prefilter);
    vec3 e = sampleTap(uv, prefilter);
    vec3 f = sampleTap(uv + texel * vec2( 2.0,  0.0), prefilter);
    vec3 g = sampleTap(uv + texel * vec2(-2.0, -2.0), prefilter);
    vec3 h = sampleTap(uv + texel * vec2( 0.0, -2.0), prefilter);
    vec3 i = sampleTap(uv + texel * vec2( 2.0, -2.0), prefilter);
    vec3 j = sampleTap(uv + texel * vec2(-1.0,  1.0), prefilter);
    vec3 k = sampleTap(uv + texel * vec2( 1.0,  1.0), prefilter);
    vec3 l = sampleTap(uv + texel * vec2(-1.0, -1.0), prefilter);
    vec3 m = sampleTap(uv + texel * vec2( 1.0, -1.0), prefilter);

    if (prefilter)
    {
        float total = 0.0;
        vec3 color = karisGroup(j, k, l, m, 0.5, total);

        color += karisGroup(a, b, d, e, 0.125, total);
        color += karisGroup(b, c, e, f, 0.125, total);
        color += karisGroup(d, e, g, h, 0.125, total);
        color += karisGroup(e, f, h, i, 0.125, total);

        return color / max(total, 1.0e-5);
    }

    return e * 0.125
        + (a + c + g + i) * 0.03125
        + (b + d + f + h) * 0.0625
        + (j + k + l + m) * 0.125;
}

vec3 tentUpsample(sampler2D mip, vec2 uv)
{
    vec2 texel = 1.0 / vec2(textureSize(mip, 0));
    vec3 color = texture(mip, uv).rgb * 4.0;

    color += (texture(mip, uv + vec2(-texel.x, 0.0)).rgb + texture(mip, uv + vec2(texel.x, 0.0)).rgb) * 2.0;
    color += (texture(mip, uv + vec2(0.0, -texel.y)).rgb + texture(mip, uv + vec2(0.0, texel.y)).rgb) * 2.0;
    color += texture(mip, uv - texel).rgb + texture(mip, uv + texel).rgb;
    color += texture(mip, uv + vec2(-texel.x, texel.y)).rgb + texture(mip, uv + vec2(texel.x, -texel.y)).rgb;

    return color / 16.0;
}

void main()
{
    if (u_mode == 0 || u_mode == 1)
    {
        fragColor = vec4(downsample13(v_uv, u_mode == 0), 1.0);
    }
    else if (u_mode == 2)
    {
        vec3 base = texture(u_sampler1, v_uv).rgb;
        vec3 up = tentUpsample(u_sampler0, v_uv);

        fragColor = vec4(mix(base, up, clamp(u_params.z, 0.0, 1.0)), 1.0);
    }
    else
    {
        vec4 source = texture(u_sampler0, v_uv);
        vec3 light = tentUpsample(u_sampler1, v_uv);
        vec3 bloom = light * max(u_params.x, 0.0) * u_strength;

        if (u_dirtStrength > 0.0)
        {
            /* Past its border the picture goes on mirrored, without a seam */
            vec2 place = 1.0 - abs(mod((v_uv - 0.5) * u_dirtSize + 0.5, 2.0) - 1.0);
            vec4 dirt = texture(u_dirt, place);

            bloom += light * toLinear(dirt.rgb) * dirt.a * toLinear(u_dirtColor) * u_dirtStrength;
        }

        vec3 result = toSRGB(max(toLinear(source.rgb) + bloom, vec3(0.0)));

        fragColor = vec4(clamp(result, 0.0, 1.0), source.a);
    }
}
