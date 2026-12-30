#version 150

in vec2 v_uv;
out vec4 fragColor;

uniform sampler2D u_sampler;
uniform float u_aspect;
uniform float u_time;

/* Basic & Photographic Color Grading */
uniform float u_exposure;
/* How the light turns into color (x = amount, y = 0 soft film, 1 strong film, 2 neutral) */
uniform vec2 u_filmCurve;
uniform float u_brightness;
uniform float u_contrast;
uniform float u_saturation;
uniform float u_vibrance;
uniform float u_hue;
uniform float u_invert;

/* White Balance (x = temperature, y = tint) */
uniform vec2 u_whiteBalance;

/* Levels (x = black, y = white, z = gamma) */
uniform vec3 u_levels;

/* Color Wheels */
uniform vec3 u_lift;
uniform vec3 u_gamma;
uniform vec3 u_gain;

/* Directional 2-Color Gradient Colorize */
uniform float u_gradientStrength;
uniform vec3 u_gradientColorA;
uniform vec3 u_gradientColorB;
uniform float u_gradientAngle;

/* Vignette (x = strength, y = smoothness) + color */
uniform vec2 u_vignette;
uniform vec3 u_vigColor;

/* Film Grain (x = strength, y = size, z = seed) */
uniform vec3 u_grain;

/* Film Finish (x = vintage, y = dust, z = lightLeak) */
uniform vec3 u_filmFinish;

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

vec3 rgb2hsl(vec3 c)
{
    float maxC = max(c.r, max(c.g, c.b));
    float minC = min(c.r, min(c.g, c.b));
    float delta = maxC - minC;
    float l = (maxC + minC) * 0.5;
    float s = delta < 1.0e-5 ? 0.0 : delta / (1.0 - abs(2.0 * l - 1.0));
    float h = 0.0;

    if (delta > 1.0e-5)
    {
        if      (maxC == c.r) h = mod((c.g - c.b) / delta, 6.0) / 6.0;
        else if (maxC == c.g) h = ((c.b - c.r) / delta + 2.0) / 6.0;
        else                  h = ((c.r - c.g) / delta + 4.0) / 6.0;
    }

    return vec3(h, s, l);
}

vec3 hsl2rgb(vec3 c)
{
    float h = c.x;
    float s = c.y;
    float l = c.z;
    float C = (1.0 - abs(2.0 * l - 1.0)) * s;
    float X = C * (1.0 - abs(mod(h * 6.0, 2.0) - 1.0));
    float m = l - C * 0.5;
    vec3 rgb;

    if      (h < 1.0 / 6.0) rgb = vec3(C, X, 0.0);
    else if (h < 2.0 / 6.0) rgb = vec3(X, C, 0.0);
    else if (h < 3.0 / 6.0) rgb = vec3(0.0, C, X);
    else if (h < 4.0 / 6.0) rgb = vec3(0.0, X, C);
    else if (h < 5.0 / 6.0) rgb = vec3(X, 0.0, C);
    else                     rgb = vec3(C, 0.0, X);

    return rgb + m;
}

float hash(vec2 p)
{
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

/* Each channel on its own, so what is very bright loses its color as in a film: soft lights and close darks */
vec3 softFilm(vec3 light)
{
    return light * (1.0 + light * 0.25) / (1.0 + light) * 1.25;
}

/* Deep darks and long highlights */
vec3 strongFilm(vec3 light)
{
    vec3 x = light * 0.8;

    return x * (2.51 * x + 0.03) / (x * (2.43 * x + 0.59) + 0.14);
}

/* Only the brightest is pressed, and all the channels at once: the colors stay */
vec3 neutralFilm(vec3 light)
{
    const float start = 0.76;
    float peak = max(light.r, max(light.g, light.b));

    if (peak <= start)
    {
        return light;
    }

    float room = 1.0 - start;
    float pressed = 1.0 - room * room / (peak + room - start);
    vec3 color = light * pressed / peak;

    return mix(color, vec3(pressed), 1.0 - 1.0 / (0.15 * (peak - pressed) + 1.0));
}

vec3 applyFilm(vec3 srgb)
{
    vec3 light = max(toLinear(srgb), vec3(0.0));
    vec3 film = u_filmCurve.y < 0.5 ? softFilm(light) : (u_filmCurve.y < 1.5 ? strongFilm(light) : neutralFilm(light));

    return toSRGB(mix(light, min(film, vec3(1.0)), clamp(u_filmCurve.x, 0.0, 1.0)));
}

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
    vec3 rgb = source.rgb;

    /* 1. Photographic Exposure (EV stops in linear RGB) */
    if (abs(u_exposure) > 0.0001)
    {
        rgb = toSRGB(max(toLinear(rgb) * exp2(u_exposure), vec3(0.0)));
    }

    if (u_filmCurve.x > 0.0001)
    {
        rgb = applyFilm(rgb);
    }

    /* 2. White Balance (Temperature + Tint preserving luminance) */
    if (abs(u_whiteBalance.x) > 0.0001 || abs(u_whiteBalance.y) > 0.0001)
    {
        vec3 bias = vec3(
            u_whiteBalance.x * 0.5 + u_whiteBalance.y * 0.25,
            -u_whiteBalance.y * 0.25,
            -u_whiteBalance.x * 0.5 + u_whiteBalance.y * 0.25
        );
        vec3 balance = exp2(bias - max(bias.r, max(bias.g, bias.b)));

        rgb *= balance / max(dot(balance, LUMA), 1.0e-4);
    }

    /* 3. Color Wheels (Lift / Gamma / Gain) */
    rgb = rgb * (vec3(1.0) + u_gain);
    rgb = sign(rgb) * pow(max(abs(rgb), vec3(1.0e-4)), max(vec3(1.0e-4), vec3(1.0) / (vec3(1.0) + u_gamma)));
    rgb = rgb + u_lift;

    /* 4. Brightness & Contrast */
    rgb = rgb + u_brightness;
    rgb = vec3(0.5) + (1.0 + u_contrast) * (rgb - vec3(0.5));

    /* 5. Saturation & Vibrance */
    float luma = dot(rgb, LUMA);
    rgb = mix(vec3(luma), rgb, 1.0 + u_saturation);

    if (abs(u_vibrance) > 0.0001)
    {
        float high = max(rgb.r, max(rgb.g, rgb.b));
        float low = min(rgb.r, min(rgb.g, rgb.b));
        float sat = clamp((high - low) / max(abs(high), 1.0e-4), 0.0, 1.0);

        rgb = mix(vec3(dot(rgb, LUMA)), rgb, 1.0 + u_vibrance * (1.0 - sat));
    }

    /* 6. Hue Shift */
    if (abs(u_hue) > 0.01)
    {
        vec3 hsl = rgb2hsl(rgb);
        hsl.x = fract(hsl.x + u_hue / 360.0);
        rgb = hsl2rgb(hsl);
    }

    /* 7. Inverted colors */
    if (u_invert > 0.0001)
    {
        rgb = clamp(rgb, 0.0, 1.0);
        rgb = mix(rgb, 1.0 - rgb, min(u_invert, 1.0));
    }

    /* 8. Levels (Black Point, White Point, Midtone Gamma) */
    if (u_levels.x > 0.0001 || abs(u_levels.y - 1.0) > 0.0001 || abs(u_levels.z - 1.0) > 0.0001)
    {
        float range = u_levels.y - u_levels.x;

        if (abs(range) < 1.0e-4)
        {
            range = range < 0.0 ? -1.0e-4 : 1.0e-4;
        }

        vec3 levels = clamp((rgb - u_levels.x) / range, 0.0, 1.0);

        rgb = pow(levels, vec3(1.0 / max(u_levels.z, 0.05)));
    }

    /* 9. Directional 2-Color Gradient Colorize */
    if (u_gradientStrength > 0.0001)
    {
        vec2 aspect = vec2(u_aspect, 1.0);
        float rad = radians(u_gradientAngle);
        vec2 dir = vec2(cos(rad), sin(rad));
        float factor = clamp(dot((v_uv * 2.0 - 1.0) * aspect, dir) / max(dot(aspect, abs(dir)), 1.0e-4), -1.0, 1.0) * 0.5 + 0.5;
        vec3 ramp = toSRGB(mix(toLinear(u_gradientColorA), toLinear(u_gradientColorB), factor));
        vec3 colored = colorizeW3C(rgb, ramp);

        rgb = mix(rgb, colored, clamp(u_gradientStrength, 0.0, 1.0));
    }

    /* 10. Radial Smooth Vignette */
    if (u_vignette.x > 0.001)
    {
        vec2 uv = v_uv - vec2(0.5);
        float dist = length(uv) * 2.0 / sqrt(2.0);
        float inner = max(0.0, 1.0 - u_vignette.y);
        float alpha = smoothstep(inner, 1.0, dist) * u_vignette.x;

        rgb = mix(rgb, u_vigColor, clamp(alpha, 0.0, 1.0));
    }

    /* 11. Film Grain */
    if (u_grain.x > 0.001)
    {
        vec2 texSize = vec2(textureSize(u_sampler, 0));
        vec2 grainUV = floor(v_uv * texSize / max(1.0, u_grain.y));
        float noise = hash(grainUV + vec2(u_grain.z));

        rgb += (noise - 0.5) * u_grain.x * 2.0;
    }

    /* 12. Vintage Flicker & Scratches */
    if (u_filmFinish.x > 0.001)
    {
        float flicker = sin(u_time * 73.0) * cos(u_time * 59.0) * 0.07 * u_filmFinish.x;
        rgb += vec3(flicker);

        float scratchX = hash(vec2(floor(v_uv.x * 250.0), floor(u_time * 16.0)));
        if (scratchX > 0.993)
        {
            rgb *= mix(1.0, 0.45, u_filmFinish.x);
        }
    }

    /* 13. Light Leak */
    if (u_filmFinish.z > 0.001)
    {
        float leakPulse = 0.7 + 0.3 * sin(u_time * 1.8);
        float leakGrad = smoothstep(1.3, 0.0, length(v_uv - vec2(0.0, 0.3)));
        vec3 leakColor = vec3(0.95, 0.48, 0.12) * leakGrad * leakPulse * u_filmFinish.z;

        rgb += leakColor;
    }

    /* 14. Dust & Projector Specks */
    if (u_filmFinish.y > 0.001)
    {
        float dustTime = floor(u_time * 12.0);
        for (int i = 0; i < 3; i++)
        {
            vec2 randPos = vec2(hash(vec2(dustTime, float(i) * 15.3)), hash(vec2(dustTime, float(i) * 31.7)));
            float spawnProb = hash(vec2(dustTime, float(i) * 7.9));
            if (spawnProb < u_filmFinish.y)
            {
                vec2 diff = v_uv - randPos;
                diff.x *= u_aspect;
                if (length(diff) < 0.006 * u_filmFinish.y)
                {
                    rgb = mix(rgb, vec3(1.0), 0.95);
                }
            }
        }
    }

    fragColor = vec4(clamp(rgb, 0.0, 1.0), source.a);
}
