#version 150

in vec2 v_uv;
out vec4 fragColor;

uniform sampler2D u_sampler;
uniform vec2 u_texelSize;
uniform float u_aspect;
uniform float u_seed;

uniform float u_strength;
uniform float u_threshold;
uniform float u_contrast;
uniform float u_edgeStrength;
uniform float u_edgeThickness;
uniform vec2 u_center;
uniform float u_blastRadius;
uniform float u_raysStrength;
uniform float u_raysDensity;
uniform float u_invert;
uniform vec3 u_darkColor;
uniform vec3 u_lightColor;

float hash(vec2 p)
{
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}

float valueNoise(vec2 p)
{
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);

    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));

    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float luma(vec3 c)
{
    return dot(c, vec3(0.299, 0.587, 0.114));
}

void main()
{
    vec4 baseSample = texture(u_sampler, v_uv);

    if (u_strength <= 0.0001)
    {
        fragColor = baseSample;
        return;
    }

    vec2 delta = v_uv - u_center;
    vec2 aspectDelta = vec2(delta.x * u_aspect, delta.y);
    float dist = length(aspectDelta);
    vec2 dir = dist > 1.0e-5 ? aspectDelta / dist : vec2(1.0, 0.0);

    /* Seamless directional noise for radial ink wedges and speedlines */
    float density = max(4.0, u_raysDensity);
    vec2 seedOffset = vec2(u_seed * 13.37, u_seed * 7.91);

    float coarseRay = valueNoise(dir * (density * 0.45) + seedOffset);
    float mediumRay = valueNoise(dir * density - seedOffset * 1.7);
    float fineRay = valueNoise(dir * (density * 2.6) + seedOffset * 3.1);
    float streakNoise = valueNoise(dir * (density * 1.15) + vec2(dist * 6.5) + seedOffset);

    float spikeProfile = coarseRay * 0.45 + mediumRay * 0.35 + fineRay * 0.20;
    float sharpSpikes = pow(clamp(spikeProfile, 0.0, 1.0), 1.6);

    /* 1. Scene luminance + radial blast core + outer ink rays */
    float sceneLum = luma(baseSample.rgb);

    /* Jagged starburst core around u_center */
    float jaggedRadius = u_blastRadius * (0.45 + 1.15 * sharpSpikes + 0.25 * (streakNoise - 0.5));
    float coreMask = u_blastRadius > 0.001 ? (1.0 - smoothstep(jaggedRadius * 0.65, max(0.002, jaggedRadius), dist)) : 0.0;

    /* Broken ink fragments and speedlines radiating outward */
    float outerReach = smoothstep(u_blastRadius * 0.25, u_blastRadius + 0.65, dist);
    float rayWedges = step(0.52, spikeProfile + (streakNoise - 0.5) * 0.35);
    float speedNeedles = step(0.74, fineRay * 0.65 + mediumRay * 0.35);
    float rayEffect = u_raysStrength * outerReach * (rayWedges * 0.65 + speedNeedles * 0.55);

    /* Combine scene brightness with blast flash and dark outer ink slashes */
    float combinedLum = sceneLum;
    combinedLum = mix(combinedLum, 1.0, coreMask * clamp(u_raysStrength * 0.85 + 0.15, 0.0, 1.0));
    combinedLum -= rayEffect * (1.0 - coreMask * 0.8);

    /* High-contrast binary/manga thresholding */
    float softness = max(0.002, (1.0 - clamp(u_contrast, 0.0, 1.0)) * 0.35);
    float binaryVal = smoothstep(u_threshold - softness, u_threshold + softness, combinedLum);

    /* 2. Sobel contour extraction (luminance + chroma difference for sketch lines) */
    float edgeMask = 0.0;
    if (u_edgeStrength > 0.001)
    {
        /* Subtle brush jitter along radial direction */
        float brushJitter = (streakNoise - 0.5) * 0.35;
        vec2 stepUV = u_texelSize * max(0.2, u_edgeThickness * (1.0 + brushJitter));

        vec3 c00 = texture(u_sampler, v_uv + vec2(-stepUV.x, -stepUV.y)).rgb;
        vec3 c10 = texture(u_sampler, v_uv + vec2( 0.0,      -stepUV.y)).rgb;
        vec3 c20 = texture(u_sampler, v_uv + vec2( stepUV.x, -stepUV.y)).rgb;
        vec3 c01 = texture(u_sampler, v_uv + vec2(-stepUV.x,  0.0)).rgb;
        vec3 c21 = texture(u_sampler, v_uv + vec2( stepUV.x,  0.0)).rgb;
        vec3 c02 = texture(u_sampler, v_uv + vec2(-stepUV.x,  stepUV.y)).rgb;
        vec3 c12 = texture(u_sampler, v_uv + vec2( 0.0,       stepUV.y)).rgb;
        vec3 c22 = texture(u_sampler, v_uv + vec2( stepUV.x,  stepUV.y)).rgb;

        vec3 gx = -c00 - 2.0 * c01 - c02 + c20 + 2.0 * c21 + c22;
        vec3 gy = -c00 - 2.0 * c10 - c20 + c02 + 2.0 * c12 + c22;

        float gradLum = length(vec2(luma(gx), luma(gy)));
        float gradChroma = max(length(vec2(gx.r, gy.r)), max(length(vec2(gx.g, gy.g)), length(vec2(gx.b, gy.b))));
        float grad = max(gradLum, gradChroma * 0.65);

        float edgeCutoff = mix(0.65, 0.12, clamp(u_edgeStrength, 0.0, 1.0));
        edgeMask = smoothstep(edgeCutoff - softness * 0.5, edgeCutoff + 0.08, grad) * clamp(u_edgeStrength, 0.0, 1.0);
    }

    /* Dual-polarity manga lines: black ink lines on light areas, white scratch lines inside dark ink areas */
    float invertedStroke = 1.0 - step(0.5, binaryVal);
    float finalVal = mix(binaryVal, invertedStroke, edgeMask);

    /* 3. Polarity inversion (flash/negative toggle) and palette mapping */
    finalVal = mix(finalVal, 1.0 - finalVal, clamp(u_invert, 0.0, 1.0));

    vec3 impactColor = mix(u_darkColor, u_lightColor, clamp(finalVal, 0.0, 1.0));
    fragColor = vec4(mix(baseSample.rgb, impactColor, clamp(u_strength, 0.0, 1.0)), baseSample.a);
}
