#version 150

in vec2 v_uv;
out vec4 fragColor;

uniform sampler2D u_sampler;
uniform sampler2D u_depthSampler;
uniform vec2 u_texelSize;
uniform float u_aspect;
uniform float u_time;
uniform float u_hasDepth;
uniform float u_depthFar;

/* Screen Lens Blur */
uniform float u_blurStrength;

/* Depth of Field (DoF) */
uniform float u_dofStrength;
uniform float u_dofFocusDistance;
uniform float u_dofFocusRange;
uniform float u_dofAutofocus;

/* Underwater */
uniform float u_underwaterStrength;
uniform float u_underwaterDistortion;
uniform float u_underwaterCaustics;
uniform float u_underwaterFog;
uniform vec3 u_underwaterColor;

const float GOLDEN_ANGLE = 2.39996323;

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

    /* 2. Depth of Field (CoC) + General Screen Lens Blur */
    float dofCoC = 0.0;
    float focusDist = u_dofFocusDistance;

    if (u_hasDepth > 0.5 && u_dofStrength > 0.001)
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
        float halfRange = max(0.002, u_dofFocusRange * 0.5);
        float outerRange = halfRange + max(0.015, u_dofFocusRange * 1.6 + 0.04);
        dofCoC = smoothstep(halfRange, outerRange, depthDiff) * clamp(u_dofStrength, 0.0, 1.0);
    }

    float screenBlur = clamp(u_blurStrength, 0.0, 1.0);
    float uwEdgeBlur = uwStr * smoothstep(0.25, 0.95, length((v_uv - vec2(0.5)) * vec2(u_aspect, 1.0))) * 0.18;
    float totalBlur = max(max(screenBlur, dofCoC), uwEdgeBlur);

    vec3 rgb = baseSample.rgb;

    if (totalBlur > 0.001)
    {
        float maxRadiusPx = mix(18.0, 22.0, step(screenBlur, dofCoC)) * totalBlur;
        vec3 acc = baseSample.rgb;
        float weightSum = 1.0;

        for (int i = 1; i <= 16; i++)
        {
            float fi = float(i);
            float r = sqrt(fi / 16.0) * maxRadiusPx;
            float theta = fi * GOLDEN_ANGLE;
            vec2 offset = vec2(cos(theta), sin(theta)) * r * u_texelSize;
            vec2 tapUV = clamp(uv + offset, vec2(0.001), vec2(0.999));

            vec3 tapColor = texture(u_sampler, tapUV).rgb;
            float tapWeight = 1.0;

            if (dofCoC > screenBlur && u_hasDepth > 0.5)
            {
                float tapDepth = readLinearDepth(tapUV);
                float tapDiff = abs(tapDepth - focusDist);
                float tapHalf = max(0.002, u_dofFocusRange * 0.5);
                float tapOuter = tapHalf + max(0.015, u_dofFocusRange * 1.6 + 0.04);
                float tapCoC = smoothstep(tapHalf, tapOuter, tapDiff) * clamp(u_dofStrength, 0.0, 1.0);

                /* Prevent sharp foreground objects from bleeding heavily into blurred background */
                if (tapDepth < pixelDepth - 0.015)
                {
                    tapWeight = max(0.08, tapCoC);
                }

                float luma = dot(tapColor, vec3(0.299, 0.587, 0.114));
                tapWeight *= 1.0 + luma * luma * 0.45 * dofCoC;
            }

            acc += tapColor * tapWeight;
            weightSum += tapWeight;
        }

        rgb = acc / max(1.0e-4, weightSum);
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
