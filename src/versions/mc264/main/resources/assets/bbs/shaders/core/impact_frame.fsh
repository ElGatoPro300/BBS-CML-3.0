#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 v_uv;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

layout(std140) uniform BBSPostImpactFrame
{
    vec3 u_darkColor;
    vec3 u_lightColor;
    vec3 u_coreColor;
    vec2 u_texelSize;
    vec2 u_center;
    /* The two terms that turn the depth buffer into blocks (DepthConvention.distanceTerms) */
    vec2 u_projection;
    float u_aspect;
    float u_seed;
    float u_hasDepth;
    float u_depthFar;
    float u_strength;
    float u_threshold;
    float u_contrast;
    float u_edgeStrength;
    float u_edgeThickness;
    float u_blastRadius;
    float u_raysStrength;
    float u_raysDensity;
    float u_smearStrength;
    float u_lightningStrength;
    float u_slashStrength;
    float u_slashAngle;
    float u_slashWidth;
    float u_depthSplit;
    float u_depthCutoff;
    float u_coreGlow;
    float u_invert;
};

#define u_sampler Sampler0
#define u_depthSampler Sampler1
#define u_terrainDepthSampler Sampler2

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

float fbm(vec2 p)
{
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 3; i++)
    {
        v += amp * valueNoise(p);
        p = p * 2.03 + vec2(17.1, 31.7);
        amp *= 0.5;
    }
    return v;
}

float luma(vec3 c)
{
    return dot(c, vec3(0.299, 0.587, 0.114));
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

float getSubjectMask(vec2 uv)
{
    if (u_hasDepth < 0.5)
    {
        return 0.0;
    }

    vec2 clampedUV = clamp(uv, vec2(0.001), vec2(0.999));
    float sceneZ = texture(u_depthSampler, clampedUV).r;
    float terrainZ = texture(u_terrainDepthSampler, clampedUV).r;

    /* Film Replays and Entities draw closer than the pre-captured terrain depth buffer */
    float depthDirection = 2.0 * u_depthFar - 1.0;
    float isReplayOrEntity = step(0.000015, (terrainZ - sceneZ) * depthDirection);

    /* Distance cutoff filter so distant background entities beyond u_depthCutoff stay background */
    float linearD = readLinearDepth(clampedUV);
    float withinCutoff = 1.0 - smoothstep(u_depthCutoff - 0.02, u_depthCutoff + 0.02, linearD);

    return isReplayOrEntity * withinCutoff;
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
    vec2 uvDir = dist > 1.0e-5 ? delta / dist : vec2(1.0, 0.0);

    /* Seamless directional noise for radial ink wedges, bristles and speedlines */
    float density = max(4.0, u_raysDensity);
    vec2 seedOffset = vec2(u_seed * 13.37, u_seed * 7.91);

    float coarseRay = valueNoise(dir * (density * 0.45) + seedOffset);
    float mediumRay = valueNoise(dir * density - seedOffset * 1.7);
    float fineRay = valueNoise(dir * (density * 2.8) + seedOffset * 3.1);
    float streakNoise = valueNoise(dir * (density * 1.15) + vec2(dist * 6.5) + seedOffset);

    float spikeProfile = coarseRay * 0.45 + mediumRay * 0.35 + fineRay * 0.20;
    float sharpSpikes = pow(clamp(spikeProfile, 0.0, 1.0), 1.6);

    /* A. Radial Brush Smear (tears and stretches scene pixels along impact rays) */
    vec2 sampleUV = v_uv;
    float dryBrushGrain = 0.0;

    if (u_smearStrength > 0.001)
    {
        float bristle = fineRay * 0.65 + mediumRay * 0.35;
        float smearReach = smoothstep(0.01, 0.35, dist);
        float pull = u_smearStrength * 0.14 * (bristle - 0.35) * smearReach;
        sampleUV = clamp(v_uv - uvDir * pull, vec2(0.001), vec2(0.999));

        float charcoalStreaks = valueNoise(dir * (density * 3.8) + vec2(dist * 18.0) - seedOffset);
        dryBrushGrain = (charcoalStreaks - 0.5) * 0.38 * u_smearStrength;
    }

    vec3 smearedRGB = texture(u_sampler, sampleUV).rgb;
    if (u_smearStrength > 0.001)
    {
        vec2 trailUV = clamp(sampleUV - uvDir * (u_smearStrength * 0.045 * fineRay), vec2(0.001), vec2(0.999));
        smearedRGB = mix(smearedRGB, texture(u_sampler, trailUV).rgb, 0.45 * clamp(u_smearStrength, 0.0, 1.0));
    }

    float subjectMask = getSubjectMask(sampleUV);

    /* 1. Scene luminance + radial blast core + outer ink rays */
    float sceneLum = luma(smearedRGB) + dryBrushGrain;

    /* Jagged starburst core around u_center */
    float jaggedRadius = u_blastRadius * (0.45 + 1.15 * sharpSpikes + 0.25 * (streakNoise - 0.5));
    float coreMask = u_blastRadius > 0.001 ? (1.0 - smoothstep(jaggedRadius * 0.65, max(0.002, jaggedRadius), dist)) : 0.0;

    /* Broken ink fragments and speedlines radiating outward */
    float outerReach = smoothstep(u_blastRadius * 0.25, u_blastRadius + 0.65, dist);
    float rayWedges = step(0.52, spikeProfile + (streakNoise - 0.5) * 0.35);
    float speedNeedles = step(0.74, fineRay * 0.65 + mediumRay * 0.35);
    float rayEffect = u_raysStrength * outerReach * (rayWedges * 0.65 + speedNeedles * 0.55);

    float combinedLum = sceneLum;
    /* Prevent the background flash core from bleaching out Replay silhouettes standing in front of it */
    float bgCoreFlash = coreMask * (1.0 - subjectMask * 0.85) * clamp(u_raysStrength * 0.85 + 0.15, 0.0, 1.0);
    combinedLum = mix(combinedLum, 1.0, bgCoreFlash);
    combinedLum -= coreMask * subjectMask * 0.22;
    combinedLum -= rayEffect * (1.0 - coreMask * 0.8) * (1.0 - subjectMask * 0.65);

    /* High-contrast binary/manga thresholding */
    float softness = max(0.002, (1.0 - clamp(u_contrast, 0.0, 1.0)) * 0.35);
    float binaryVal = smoothstep(u_threshold - softness, u_threshold + softness, combinedLum);

    /* D. Replay & Depth Silhouette Split (bright/red Replay silhouette over dark center burst & bright outer borders) */
    float splitFactor = clamp(u_depthSplit, 0.0, 1.0);
    float bgDarkBurst = 0.0;
    if (u_hasDepth > 0.5 && splitFactor > 0.001)
    {
        /* Foreground Replay pushed toward bright/light fill (e.g. Red) while preserving deep internal creases */
        float fgVal = smoothstep(u_threshold * 0.38 - softness, u_threshold * 0.38 + softness, sceneLum + 0.32);

        /* Center behind the Replay becomes a jagged Dark Ink explosion; outer borders become Bright with Dark speedlines */
        float bgBurstRadius = max(0.16, u_blastRadius * 1.35) * (0.50 + 1.05 * sharpSpikes + 0.25 * (streakNoise - 0.5));
        bgDarkBurst = 1.0 - smoothstep(bgBurstRadius * 0.70, max(0.01, bgBurstRadius), dist);

        float outerSpikes = step(0.56, spikeProfile + (streakNoise - 0.5) * 0.30) * u_raysStrength;
        float outerBg = smoothstep(u_threshold - softness, u_threshold + softness, sceneLum + 0.22 - outerSpikes * 0.90);
        float bgVal = mix(outerBg, 0.0, bgDarkBurst);

        float depthComposite = mix(bgVal, fgVal, subjectMask);
        binaryVal = mix(binaryVal, depthComposite, splitFactor);
    }

    /* 2. Sobel contour extraction (luminance + chroma + depth discontinuity + Replay silhouette outline) */
    float edgeMask = 0.0;
    float subjectEdge = 0.0;
    float brushJitter = (streakNoise - 0.5) * 0.35;
    vec2 stepUV = u_texelSize * max(0.2, u_edgeThickness * (1.0 + brushJitter));

    if (u_hasDepth > 0.5)
    {
        float sL = getSubjectMask(sampleUV - vec2(stepUV.x * 1.4, 0.0));
        float sR = getSubjectMask(sampleUV + vec2(stepUV.x * 1.4, 0.0));
        float sD = getSubjectMask(sampleUV - vec2(0.0, stepUV.y * 1.4));
        float sU = getSubjectMask(sampleUV + vec2(0.0, stepUV.y * 1.4));
        subjectEdge = clamp(abs(sR - sL) + abs(sU - sD), 0.0, 1.0);
    }

    if (u_edgeStrength > 0.001)
    {
        vec3 c00 = texture(u_sampler, sampleUV + vec2(-stepUV.x, -stepUV.y)).rgb;
        vec3 c10 = texture(u_sampler, sampleUV + vec2( 0.0,      -stepUV.y)).rgb;
        vec3 c20 = texture(u_sampler, sampleUV + vec2( stepUV.x, -stepUV.y)).rgb;
        vec3 c01 = texture(u_sampler, sampleUV + vec2(-stepUV.x,  0.0)).rgb;
        vec3 c21 = texture(u_sampler, sampleUV + vec2( stepUV.x,  0.0)).rgb;
        vec3 c02 = texture(u_sampler, sampleUV + vec2(-stepUV.x,  stepUV.y)).rgb;
        vec3 c12 = texture(u_sampler, sampleUV + vec2( 0.0,       stepUV.y)).rgb;
        vec3 c22 = texture(u_sampler, sampleUV + vec2( stepUV.x,  stepUV.y)).rgb;

        vec3 gx = -c00 - 2.0 * c01 - c02 + c20 + 2.0 * c21 + c22;
        vec3 gy = -c00 - 2.0 * c10 - c20 + c02 + 2.0 * c12 + c22;

        float gradLum = length(vec2(luma(gx), luma(gy)));
        float gradChroma = max(length(vec2(gx.r, gy.r)), max(length(vec2(gx.g, gy.g)), length(vec2(gx.b, gy.b))));
        float grad = max(gradLum, gradChroma * 0.65);

        if (u_hasDepth > 0.5)
        {
            float d00 = readLinearDepth(sampleUV + vec2(-stepUV.x, -stepUV.y));
            float d10 = readLinearDepth(sampleUV + vec2( 0.0,      -stepUV.y));
            float d20 = readLinearDepth(sampleUV + vec2( stepUV.x, -stepUV.y));
            float d01 = readLinearDepth(sampleUV + vec2(-stepUV.x,  0.0));
            float d21 = readLinearDepth(sampleUV + vec2( stepUV.x,  0.0));
            float d02 = readLinearDepth(sampleUV + vec2(-stepUV.x,  stepUV.y));
            float d12 = readLinearDepth(sampleUV + vec2( 0.0,       stepUV.y));
            float d22 = readLinearDepth(sampleUV + vec2( stepUV.x,  stepUV.y));

            float dgx = -d00 - 2.0 * d01 - d02 + d20 + 2.0 * d21 + d22;
            float dgy = -d00 - 2.0 * d10 - d20 + d02 + 2.0 * d12 + d22;
            float gradDepth = length(vec2(dgx, dgy)) * 9.5;
            grad = max(grad, gradDepth);
        }

        float edgeCutoff = mix(0.65, 0.12, clamp(u_edgeStrength, 0.0, 1.0));
        edgeMask = smoothstep(edgeCutoff - softness * 0.5, edgeCutoff + 0.08, grad) * clamp(u_edgeStrength, 0.0, 1.0);

        /* Suppress noisy background grass/terrain edges inside the dark center explosion so the Replay silhouette pops cleanly */
        float bgNoiseSuppression = (1.0 - subjectMask) * bgDarkBurst * splitFactor * 0.88;
        edgeMask *= (1.0 - bgNoiseSuppression);
    }

    /* Dual-polarity manga lines: black ink lines on light/red areas (including Replay body), light scratch lines on dark areas */
    float invertedStroke = 1.0 - step(0.5, binaryVal);
    float finalVal = mix(binaryVal, invertedStroke, edgeMask);

    /* Crisp dark silhouette outline around Replay boundary so it separates cleanly from both center burst and outer rays */
    float silhouetteOutline = subjectEdge * max(clamp(u_edgeStrength, 0.0, 1.0), splitFactor);
    finalVal = mix(finalVal, 1.0 - step(0.5, binaryVal), silhouetteOutline * (1.0 - splitFactor));
    finalVal = mix(finalVal, 0.0, silhouetteOutline * splitFactor);

    /* C1. Linear Impact Slash (diagonal sword/punch flash beam) */
    float slashCoreMask = 0.0;
    if (u_slashStrength > 0.001)
    {
        float rad = radians(u_slashAngle);
        vec2 slashNormal = vec2(-sin(rad), cos(rad));
        vec2 slashTangent = vec2(cos(rad), sin(rad));

        float perpDist = abs(dot(aspectDelta, slashNormal));
        float alongDist = abs(dot(aspectDelta, slashTangent));

        float slashJitter = (fineRay - 0.5) * 0.45 + (streakNoise - 0.5) * 0.35;
        float dynamicWidth = max(0.002, u_slashWidth * (1.0 - alongDist * 0.35) * (1.0 + slashJitter));

        float slashBeam = 1.0 - smoothstep(dynamicWidth * 0.4, dynamicWidth, perpDist);
        float slashBorder = smoothstep(dynamicWidth * 0.35, dynamicWidth * 0.75, perpDist)
            * (1.0 - smoothstep(dynamicWidth * 0.75, dynamicWidth * 1.45, perpDist));

        slashCoreMask = slashBeam * clamp(u_slashStrength, 0.0, 1.0);
        /* Dark ragged border around the bright slash */
        finalVal = mix(finalVal, 0.0, slashBorder * clamp(u_slashStrength, 0.0, 1.0) * step(0.45, fineRay));
        finalVal = mix(finalVal, 1.0, slashCoreMask);
    }

    /* C2. Black Lightning / Haki Bolts (jagged branching radial lightning) */
    float boltHaloMask = 0.0;
    if (u_lightningStrength > 0.001)
    {
        vec2 warpP = aspectDelta * 3.8 + seedOffset * 0.5;
        vec2 warp = vec2(
            fbm(warpP + vec2(u_seed * 2.1, -u_seed * 1.3)),
            fbm(warpP + vec2(-u_seed * 1.7, u_seed * 2.9))
        ) - 0.5;

        vec2 warpedDelta = aspectDelta + warp * (0.16 + dist * 0.28);
        float wDist = length(warpedDelta);
        vec2 wDir = wDist > 1.0e-5 ? warpedDelta / wDist : dir;

        float boltWave1 = valueNoise(wDir * 7.5 + warp * 3.2 + vec2(dist * 1.8) + seedOffset);
        float boltWave2 = valueNoise(wDir * 15.0 - warp * 4.5 + vec2(dist * 3.4) - seedOffset * 1.3);

        float ridge1 = 1.0 - abs(boltWave1 * 2.0 - 1.0);
        float ridge2 = 1.0 - abs(boltWave2 * 2.0 - 1.0);

        float thicknessMod = 0.45 + 0.75 * valueNoise(vec2(dist * 10.0, u_seed * 5.0));
        float mainBolt = smoothstep(1.0 - 0.065 * thicknessMod, 1.0, ridge1);
        float subBolt = smoothstep(1.0 - 0.04 * thicknessMod, 1.0, ridge2) * smoothstep(0.65, 0.95, ridge1);

        float radialFade = smoothstep(0.01, 0.08, dist) * (1.0 - smoothstep(0.55, 1.35, dist));
        float boltCore = clamp((mainBolt + subBolt * 0.75) * radialFade * u_lightningStrength, 0.0, 1.0);

        float haloRidge = smoothstep(1.0 - 0.14 * thicknessMod, 1.0 - 0.055 * thicknessMod, ridge1);
        boltHaloMask = clamp(haloRidge * radialFade * u_lightningStrength, 0.0, 1.0);

        /* Bright energy halo around dark ink lightning core */
        finalVal = mix(finalVal, 1.0, boltHaloMask * 0.85);
        finalVal = mix(finalVal, 0.0, boltCore);
    }

    /* 3. Polarity inversion (flash/negative toggle) */
    finalVal = mix(finalVal, 1.0 - finalVal, clamp(u_invert, 0.0, 1.0));
    finalVal = clamp(finalVal, 0.0, 1.0);

    /* B. 3-Color Hot-Spot Ramp (dark ink -> light flash -> incandescent core) */
    vec3 brightPalette = u_lightColor;
    if (u_coreGlow > 0.001)
    {
        float radialGlow = exp(-dist * dist / max(0.01, u_blastRadius * u_blastRadius * 1.8 + 0.12));
        float rayGlow = radialGlow * (0.65 + 0.65 * sharpSpikes);
        float hotSpot = clamp((rayGlow + slashCoreMask * 0.85 + boltHaloMask * 0.75) * u_coreGlow, 0.0, 1.0);
        brightPalette = mix(u_lightColor, u_coreColor, hotSpot);
    }

    vec3 impactColor = mix(u_darkColor, brightPalette, finalVal);
    fragColor = vec4(mix(baseSample.rgb, impactColor, clamp(u_strength, 0.0, 1.0)), baseSample.a);
}
