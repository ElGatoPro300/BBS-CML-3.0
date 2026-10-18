#ifndef BBS_BBS_COLOR_ADJUSTMENTS_GLSL
#define BBS_BBS_COLOR_ADJUSTMENTS_GLSL

vec3 bbsShiftHue(vec3 rgb, float turns)
{
    float high = max(rgb.r, max(rgb.g, rgb.b));
    float low = min(rgb.r, min(rgb.g, rgb.b));
    float chroma = high - low;

    if (chroma <= 0.000001 || fract(turns) == 0.0)
    {
        return rgb;
    }

    float hue;

    if (high == rgb.r)
    {
        hue = (rgb.g - rgb.b) / chroma;
    }
    else if (high == rgb.g)
    {
        hue = (rgb.b - rgb.r) / chroma + 2.0;
    }
    else
    {
        hue = (rgb.r - rgb.g) / chroma + 4.0;
    }

    vec3 channels = clamp(abs(fract(hue / 6.0 + turns + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);

    return vec3(low) + chroma * channels;
}

vec3 bbsAdjustColor(vec3 source, vec4 adjustments)
{
    vec3 color = bbsShiftHue(source, adjustments.z);
    float gray = dot(color, vec3(0.2126, 0.7152, 0.0722));
    color = mix(vec3(gray), color, adjustments.w);
    color = (color - 0.5) * adjustments.y + 0.5 + adjustments.x;
    return clamp(color, 0.0, 1.0);
}
#endif
