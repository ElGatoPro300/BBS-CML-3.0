#version 150

in vec2 v_uv;
out vec4 fragColor;

uniform sampler2D u_sampler;
uniform float u_aspect;

/* Pro Color Grading */
uniform float u_exposure;
uniform float u_vibrance;
uniform float u_temperature;
uniform float u_tint;
uniform float u_levelsBlack;
uniform float u_levelsWhite;
uniform float u_levelsGamma;

/* Gradient / Colorize */
uniform float u_gradientStrength;
uniform vec3 u_gradientColorA;
uniform vec3 u_gradientColorB;
uniform float u_gradientAngle;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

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

/* W3C "color" blend mode: applies tint hue/saturation while preserving source luminance */
vec3 colorizeW3C(vec3 color, vec3 tint)
{
    float luma = clamp(dot(color, LUMA), 0.0, 1.0);
    vec3 result = tint + (luma - dot(tint, LUMA));
    float low = min(result.r, min(result.g, result.b));
    float high = max(result.r, max(result.g, result.b));

    if (low < 0.0)
    {
        result = luma + (result - luma) * luma / max(luma - low, 1.0e-4);
    }

    if (high > 1.0)
    {
        result = luma + (result - luma) * (1.0 - luma) / max(high - luma, 1.0e-4);
    }

    return result;
}

void main()
{
    vec4 source = texture(u_sampler, v_uv);
    vec3 color = source.rgb;

    /* 1. Photographic Exposure (EV stops in linear RGB) */
    if (abs(u_exposure) > 0.0001)
    {
        color = toSRGB(max(toLinear(color) * exp2(u_exposure), vec3(0.0)));
    }

    /* 2. Luminance-preserving White Balance (Temperature + Tint) */
    if (abs(u_temperature) > 0.0001 || abs(u_tint) > 0.0001)
    {
        vec3 bias = vec3(
            u_temperature * 0.5 + u_tint * 0.25,
            -u_tint * 0.25,
            -u_temperature * 0.5 + u_tint * 0.25
        );
        vec3 balance = exp2(bias - max(bias.r, max(bias.g, bias.b)));

        color *= balance / max(dot(balance, LUMA), 1.0e-4);
    }

    /* 3. Smart Vibrance (boosts muted colors while protecting saturated ones) */
    if (abs(u_vibrance) > 0.0001)
    {
        float high = max(color.r, max(color.g, color.b));
        float low = min(color.r, min(color.g, color.b));
        float sat = clamp((high - low) / max(abs(high), 1.0e-4), 0.0, 1.0);

        color = mix(vec3(dot(color, LUMA)), color, 1.0 + u_vibrance * (1.0 - sat));
    }

    /* 4. Levels (Black Point, White Point, Midtone Gamma) */
    if (u_levelsBlack > 0.0001 || abs(u_levelsWhite - 1.0) > 0.0001 || abs(u_levelsGamma - 1.0) > 0.0001)
    {
        float range = u_levelsWhite - u_levelsBlack;

        if (abs(range) < 1.0e-4)
        {
            range = range < 0.0 ? -1.0e-4 : 1.0e-4;
        }

        vec3 levels = clamp((color - u_levelsBlack) / range, 0.0, 1.0);
        float invGamma = 1.0 / max(u_levelsGamma, 0.05);

        color = pow(levels, vec3(invGamma));
    }

    /* 5. Directional 2-Color Gradient Colorize (W3C color blend in linear RGB) */
    if (u_gradientStrength > 0.0001)
    {
        vec2 aspect = vec2(u_aspect, 1.0);
        float rad = radians(u_gradientAngle);
        vec2 dir = vec2(cos(rad), sin(rad));
        float factor = clamp(dot((v_uv * 2.0 - 1.0) * aspect, dir) / max(dot(aspect, abs(dir)), 1.0e-4), -1.0, 1.0) * 0.5 + 0.5;
        vec3 ramp = toSRGB(mix(toLinear(u_gradientColorA), toLinear(u_gradientColorB), factor));
        vec3 colored = colorizeW3C(color, ramp);

        color = mix(color, colored, clamp(u_gradientStrength, 0.0, 1.0));
    }

    fragColor = vec4(clamp(color, 0.0, 1.0), source.a);
}
