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
    float u_aspect;
    float u_time;
    float u_hasDepth;
    float u_depthFar;
    float u_dofStrength;
    float u_dofFocusDistance;
    float u_dofFocusRange;
    float u_dofAutofocus;
    float u_underwaterStrength;
    float u_underwaterDistortion;
    float u_underwaterCaustics;
    float u_underwaterFog;
};

#define u_sampler Sampler0
#define u_depthSampler Sampler1

const float GOLDEN_ANGLE = 2.39996323;
const float TWO_PI = 6.28318531;
const int DOF_SAMPLES = 32;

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

float readLinearDepth(vec2 uv)
{
    if (u_hasDepth < 0.5)
    {
        return 0.0;
    }

    float z = texture(u_depthSampler, clamp(uv, vec2(0.001), vec2(0.999))).r;
    float nearPlane = 0.05;
    float farPlane = 160.0;
    z = abs(z - (1.0 - u_depthFar));
    float ndc = z * 2.0 - 1.0;
    float linear = (2.0 * nearPlane) / max(1.0e-4, farPlane + nearPlane - ndc * (farPlane - nearPlane));

    return clamp(linear, 0.0, 1.0);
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

    /* 2. Depth of Field (CoC) + Underwater Edge Blur */
    float dofCoC = 0.0;
    float focusDist = u_dofFocusDistance;
    float halfRange = max(0.002, u_dofFocusRange * 0.5);
    float outerRange = halfRange + max(0.015, u_dofFocusRange * 1.6 + 0.04);
    float clampedDof = clamp(u_dofStrength, 0.0, 1.0);

    if (u_hasDepth > 0.5 && clampedDof > 0.001)
    {
        if (u_dofAutofocus > 0.001)
        {
            float c0 = readLinearDepth(vec2(0.5, 0.5));
            float c1 = readLinearDepth(vec2(0.49, 0.5));
            float c2 = readLinearDepth(vec2(0.51, 0.5));
            float c3 = readLinearDepth(vec2(0.5, 0.49));
            float c4 = readLinearDepth(vec2(0.5, 0.51));
            float centerDepth = (c0 * 2.0 + c1 + c2 + c3 + c4) / 6.0;
            focusDist = mix(focusDist, centerDepth, clamp(u_dofAutofocus, 0.0, 1.0));
        }

        float depthDiff = abs(pixelDepth - focusDist);
        dofCoC = smoothstep(halfRange, outerRange, depthDiff) * clampedDof;
    }

    float uwEdgeBlur = uwStr * smoothstep(0.25, 0.95, length((v_uv - vec2(0.5)) * vec2(u_aspect, 1.0))) * 0.18;
    float totalBlur = max(dofCoC, uwEdgeBlur);

    vec3 rgb = baseSample.rgb;

    if (totalBlur > 0.001)
    {
        float maxRadiusPx = 22.0 * totalBlur;
        float angleOffset = interleavedGradientNoise(gl_FragCoord.xy) * TWO_PI;
        vec3 acc = max(toLinear(baseSample.rgb), vec3(0.0));
        float weightSum = 1.0;

        for (int i = 1; i <= DOF_SAMPLES; i++)
        {
            float fi = float(i);
            float r = sqrt((fi - 0.5) / float(DOF_SAMPLES)) * maxRadiusPx;
            float theta = fi * GOLDEN_ANGLE + angleOffset;
            vec2 offset = vec2(cos(theta), sin(theta)) * r * u_texelSize;
            vec2 tapUV = clamp(uv + offset, vec2(0.001), vec2(0.999));

            vec3 tapLinear = max(toLinear(texture(u_sampler, tapUV).rgb), vec3(0.0));
            float tapWeight = 1.0;

            if (dofCoC > 0.001 && u_hasDepth > 0.5)
            {
                float tapDepth = readLinearDepth(tapUV);
                float tapDiff = abs(tapDepth - focusDist);
                float tapCoC = smoothstep(halfRange, outerRange, tapDiff) * clampedDof;

                /* Prevent sharp foreground objects from bleeding heavily into blurred background */
                float fgFactor = smoothstep(0.005, 0.03, pixelDepth - tapDepth);
                tapWeight = mix(1.0, max(0.08, tapCoC), fgFactor);

                /* Subtle optical bokeh highlight weighting in linear space */
                float luma = dot(tapLinear, vec3(0.2126, 0.7152, 0.0722));
                tapWeight *= 1.0 + luma * 0.55 * dofCoC;
            }

            acc += tapLinear * tapWeight;
            weightSum += tapWeight;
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
        rgb = mix(rgb, vec3(rDisp, rgb.g, bDisp), uwStr * 0.35 * (1.0 - totalBlur * 0.7));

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
