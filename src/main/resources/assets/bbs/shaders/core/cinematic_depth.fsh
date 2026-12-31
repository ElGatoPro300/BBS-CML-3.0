#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 v_uv;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(std140) uniform BBSPostCinematicDepth
{
    vec3 u_underwaterColor;
    vec2 u_texelSize;
    /* The two terms that turn the depth buffer into blocks (DepthConvention.distanceTerms) */
    vec2 u_projection;
    float u_aspect;
    float u_time;
    float u_hasDepth;
    float u_underwaterStrength;
    float u_underwaterDistortion;
    float u_underwaterCaustics;
    float u_underwaterFog;
};

#define u_sampler Sampler0
#define u_depthSampler Sampler1

const float GOLDEN_ANGLE = 2.39996323;
const float TWO_PI = 6.28318531;
const int BLUR_SAMPLES = 32;

float interleavedGradientNoise(vec2 coord)
{
    return fract(52.9829189 * fract(dot(coord, vec2(0.06711056, 0.00583715))));
}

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

/* The depth from 0 to 1 as it is with a render distance of 12 chunks, whatever the one of the game is */
float readLinearDepth(vec2 uv)
{
    if (u_hasDepth < 0.5)
    {
        return 0.0;
    }

    float buffer = texture(u_depthSampler, clamp(uv, vec2(0.001), vec2(0.999))).r;

    /* The depth is reversed since 26.2: what is far is close to 0 */
    if (buffer <= 0.0)
    {
        return 1.0;
    }

    float blocks = u_projection.y / max(buffer + u_projection.x, 1.0e-6);

    return clamp(0.1 / (0.079172 + 15.996041 / blocks), 0.0, 1.0);
}

float causticLayer(vec2 uv, float t)
{
    vec2 p = mod(uv * 6.2831853, 6.2831853) - 250.0;
    vec2 i = p;
    float c = 1.0;
    float inten = 0.005;

    for (int n = 0; n < 3; n++)
    {
        float timeVal = t * (1.0 - (3.5 / float(n + 1)));
        i = p + vec2(cos(timeVal - i.x) + sin(timeVal + i.y), sin(timeVal - i.y) + cos(timeVal + i.x));
        c += 1.0 / length(vec2(p.x / (sin(i.x + timeVal) / inten), p.y / (cos(i.y + timeVal) / inten)));
    }

    c /= 3.0;
    c = 1.17 - pow(c, 1.4);

    return clamp(pow(abs(c), 7.0), 0.0, 1.0);
}

void main()
{
    vec2 uv = v_uv;

    /* 1. Underwater fluid wave refraction */
    float uwStr = clamp(u_underwaterStrength, 0.0, 1.0);
    if (uwStr > 0.001 && u_underwaterDistortion > 0.001)
    {
        float distAmt = uwStr * u_underwaterDistortion * 0.012;
        float t = u_time * 1.65;
        vec2 wave = vec2(
            sin(uv.y * 14.0 + t * 1.3) * 0.6 + cos(uv.x * 9.0 - t * 0.9) * 0.4,
            cos(uv.x * 13.0 + t * 1.1) * 0.6 + sin(uv.y * 10.0 + t * 0.8) * 0.4
        );
        uv = clamp(uv + wave * distAmt, vec2(0.001), vec2(0.999));
    }

    vec4 baseSample = texture(u_sampler, uv);
    float pixelDepth = readLinearDepth(uv);

    /* 2. Blur at the edges */
    float uwEdgeBlur = uwStr * smoothstep(0.25, 0.95, length((v_uv - vec2(0.5)) * vec2(u_aspect, 1.0))) * 0.18;

    vec3 rgb = baseSample.rgb;

    if (uwEdgeBlur > 0.001)
    {
        float maxRadiusPx = 22.0 * uwEdgeBlur;
        float angleOffset = interleavedGradientNoise(gl_FragCoord.xy) * TWO_PI;
        vec3 acc = max(toLinear(baseSample.rgb), vec3(0.0));
        float weightSum = 1.0;

        for (int i = 1; i <= BLUR_SAMPLES; i++)
        {
            float fi = float(i);
            float r = sqrt((fi - 0.5) / float(BLUR_SAMPLES)) * maxRadiusPx;
            float theta = fi * GOLDEN_ANGLE + angleOffset;
            vec2 offset = vec2(cos(theta), sin(theta)) * r * u_texelSize;
            vec2 tapUV = clamp(uv + offset, vec2(0.001), vec2(0.999));

            vec3 tapLinear = max(toLinear(texture(u_sampler, tapUV).rgb), vec3(0.0));
            acc += tapLinear;
            weightSum += 1.0;
        }

        rgb = toSRGB(acc / max(1.0e-4, weightSum));
    }

    /* 3. Underwater dispersion, caustics, depth fog & aquatic vignette */
    if (uwStr > 0.001)
    {
        /* Subtle aquatic chromatic edge dispersion */
        vec2 centerVec = uv - vec2(0.5);
        float edgeDist = length(centerVec);
        vec2 dispOffset = centerVec * edgeDist * 0.014 * uwStr * (0.35 + u_underwaterDistortion * 0.65);
        float rDisp = texture(u_sampler, clamp(uv + dispOffset, vec2(0.001), vec2(0.999))).r;
        float bDisp = texture(u_sampler, clamp(uv - dispOffset, vec2(0.001), vec2(0.999))).b;
        rgb = mix(rgb, vec3(rDisp, rgb.g, bDisp), uwStr * 0.35 * (1.0 - uwEdgeBlur * 0.7));

        /* Animated shimmering light caustics over underwater geometry */
        if (u_underwaterCaustics > 0.001)
        {
            vec2 causticUV = vec2(uv.x * u_aspect, uv.y) * 1.35;
            float caustic = causticLayer(causticUV, u_time * 0.55);
            float depthFade = u_hasDepth > 0.5 ? (1.0 - smoothstep(0.05, 0.65, pixelDepth)) : 0.75;
            float topBoost = smoothstep(0.0, 0.85, uv.y) * 0.65 + 0.35;
            vec3 causticTint = mix(vec3(0.55, 0.92, 1.0), u_underwaterColor + vec3(0.45), 0.35);
            rgb += causticTint * caustic * u_underwaterCaustics * uwStr * depthFade * topBoost * 0.42;
        }

        /* Light absorption & depth-based underwater fog */
        vec3 absorbed = rgb * mix(vec3(1.0), vec3(0.55, 0.88, 0.98), uwStr * 0.65);
        float depthFog = u_hasDepth > 0.5
            ? (1.0 - exp(-pixelDepth * (2.2 + u_underwaterFog * 11.0))) * u_underwaterFog
            : u_underwaterFog * 0.45;
        float fogMix = clamp((depthFog + 0.16) * uwStr, 0.0, 0.92);
        rgb = mix(absorbed, u_underwaterColor, fogMix);

        /* Soft deep-water vignette */
        float uwVig = smoothstep(0.35, 1.05, edgeDist * 1.414) * uwStr * 0.48;
        rgb = mix(rgb, u_underwaterColor * 0.32, clamp(uwVig, 0.0, 1.0));
    }

    fragColor = vec4(clamp(rgb, 0.0, 1.0), baseSample.a);
}
