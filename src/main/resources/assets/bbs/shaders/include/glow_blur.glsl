#ifndef BBS_GLOW_BLUR_GLSL
#define BBS_GLOW_BLUR_GLSL

/* Fixed-tap Gaussian kernel: radius is measured in viewport pixels, independent of pack bloom. */
vec3 glowBlur(sampler2D source, vec2 uv, vec2 direction)
{
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int i = -16; i <= 16; i++)
    {
        float offset = float(i) / 16.0;
        float weight = exp(-4.5 * offset * offset);
        vec2 sampleUV = uv + direction * offset;
        if (all(greaterThanEqual(sampleUV, vec2(0.0))) && all(lessThanEqual(sampleUV, vec2(1.0))))
            sum += texture(source, sampleUV).rgb * weight;
        total += weight;
    }
    return sum / total;
}
#endif
