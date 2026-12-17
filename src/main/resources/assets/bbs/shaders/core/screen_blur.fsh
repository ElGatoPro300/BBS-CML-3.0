#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 v_uv;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(std140) uniform BBSPostScreenBlur
{
    int u_mode;
    float u_blend;
};

#define u_sampler0 Sampler0
#define u_sampler1 Sampler1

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

vec3 sampleTap(sampler2D tex, vec2 uv, bool linearize)
{
    vec3 color = texture(tex, clamp(uv, vec2(0.0005), vec2(0.9995))).rgb;

    return linearize ? max(toLinear(color), vec3(0.0)) : color;
}

/* 13-tap energy-conserving downsample filter (prevents aliasing & shimmering) */
vec3 downsample13(sampler2D tex, vec2 uv, bool linearize)
{
    vec2 texel = 1.0 / vec2(textureSize(tex, 0));

    vec3 a = sampleTap(tex, uv + texel * vec2(-2.0,  2.0), linearize);
    vec3 b = sampleTap(tex, uv + texel * vec2( 0.0,  2.0), linearize);
    vec3 c = sampleTap(tex, uv + texel * vec2( 2.0,  2.0), linearize);
    vec3 d = sampleTap(tex, uv + texel * vec2(-2.0,  0.0), linearize);
    vec3 e = sampleTap(tex, uv, linearize);
    vec3 f = sampleTap(tex, uv + texel * vec2( 2.0,  0.0), linearize);
    vec3 g = sampleTap(tex, uv + texel * vec2(-2.0, -2.0), linearize);
    vec3 h = sampleTap(tex, uv + texel * vec2( 0.0, -2.0), linearize);
    vec3 i = sampleTap(tex, uv + texel * vec2( 2.0, -2.0), linearize);
    vec3 j = sampleTap(tex, uv + texel * vec2(-1.0,  1.0), linearize);
    vec3 k = sampleTap(tex, uv + texel * vec2( 1.0,  1.0), linearize);
    vec3 l = sampleTap(tex, uv + texel * vec2(-1.0, -1.0), linearize);
    vec3 m = sampleTap(tex, uv + texel * vec2( 1.0, -1.0), linearize);

    return e * 0.125
        + (a + c + g + i) * 0.03125
        + (b + d + f + h) * 0.0625
        + (j + k + l + m) * 0.125;
}

/* 9-tap tent filter for smooth, ring-free upsampling */
vec3 tentFilter(sampler2D tex, vec2 uv, float radiusScale, bool linearize)
{
    vec2 texel = (1.0 / vec2(textureSize(tex, 0))) * radiusScale;
    vec3 color = sampleTap(tex, uv, linearize) * 4.0;

    color += (sampleTap(tex, uv + vec2(-texel.x, 0.0), linearize) + sampleTap(tex, uv + vec2(texel.x, 0.0), linearize)) * 2.0;
    color += (sampleTap(tex, uv + vec2(0.0, -texel.y), linearize) + sampleTap(tex, uv + vec2(0.0, texel.y), linearize)) * 2.0;
    color += sampleTap(tex, uv - texel, linearize) + sampleTap(tex, uv + texel, linearize);
    color += sampleTap(tex, uv + vec2(-texel.x, texel.y), linearize) + sampleTap(tex, uv + vec2(texel.x, -texel.y), linearize);

    return color / 16.0;
}

void main()
{
    if (u_mode == 0 || u_mode == 1)
    {
        fragColor = vec4(downsample13(u_sampler0, v_uv, u_mode == 0), 1.0);
    }
    else if (u_mode == 2)
    {
        vec3 up = tentFilter(u_sampler0, v_uv, 1.0, false);

        if (u_blend < 0.999)
        {
            vec3 base = texture(u_sampler1, clamp(v_uv, vec2(0.0005), vec2(0.9995))).rgb;

            up = mix(base, up, clamp(u_blend, 0.0, 1.0));
        }

        fragColor = vec4(up, 1.0);
    }
    else
    {
        vec4 source = texture(u_sampler0, v_uv);
        vec3 blurred = tentFilter(u_sampler1, v_uv, 1.0, false);

        if (u_blend < 0.999)
        {
            float t = clamp(u_blend, 0.0, 1.0);
            vec3 fine = tentFilter(u_sampler0, v_uv, t * 1.15, true);

            blurred = mix(fine, blurred, smoothstep(0.0, 1.0, t));
        }

        vec3 result = toSRGB(max(blurred, vec3(0.0)));

        fragColor = vec4(clamp(result, 0.0, 1.0), source.a);
    }
}
