#version 150

in vec2 v_uv;
out vec4 fragColor;

uniform sampler2D u_sampler;
uniform sampler2D u_depthSampler;
uniform float u_hasDepth;
/* The two terms that turn the depth buffer into blocks (DepthConvention.distanceTerms) */
uniform vec2 u_projection;
uniform vec2 u_texelSize;
uniform float u_aspect;
uniform float u_time;
uniform float u_seed;

/* Pixelate: x = strength, y = size (px), z = color levels (0 = off), w = dither */
uniform vec4 u_pixelate;

/* Digital Glitch: x = strength, y = blocks, z = speed */
uniform vec3 u_glitch;

/* Anime Speedlines: x = strength, y = density, z = clear radius, w = speed */
uniform vec4 u_speedlines;
uniform vec3 u_speedlinesColor;

/* CRT Monitor: x = strength, y = curvature, z = scanlines, w = pixels that each line is times wider */
uniform vec4 u_crt;

/* Comic Halftone: x = strength, y = scale, z = angle (deg) */
uniform vec3 u_halftone;
/* Halftone Depth / Spider-Verse: x = depthMode, y = focusDist, z = focusRange, w = autofocus */
uniform vec4 u_halftoneDepth;
/* Halftone Comic extras: x = cmykShift, y = shadowHatching, z = pixels of the picture in one of the effect */
uniform vec3 u_halftoneComic;

float hash12(vec2 p)
{
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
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

float valueNoise(vec2 p)
{
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);

    float a = hash12(i);
    float b = hash12(i + vec2(1.0, 0.0));
    float c = hash12(i + vec2(0.0, 1.0));
    float d = hash12(i + vec2(1.0, 1.0));

    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

/* 4x4 Bayer ordered dithering threshold in [0, 1) */
float bayer4x4(vec2 pixelCoord)
{
    int x = int(mod(floor(pixelCoord.x), 4.0));
    int y = int(mod(floor(pixelCoord.y), 4.0));
    int idx = y * 4 + x;

    if (idx == 0)  return  0.0 / 16.0;
    if (idx == 1)  return  8.0 / 16.0;
    if (idx == 2)  return  2.0 / 16.0;
    if (idx == 3)  return 10.0 / 16.0;
    if (idx == 4)  return 12.0 / 16.0;
    if (idx == 5)  return  4.0 / 16.0;
    if (idx == 6)  return 14.0 / 16.0;
    if (idx == 7)  return  6.0 / 16.0;
    if (idx == 8)  return  3.0 / 16.0;
    if (idx == 9)  return 11.0 / 16.0;
    if (idx == 10) return  1.0 / 16.0;
    if (idx == 11) return  9.0 / 16.0;
    if (idx == 12) return 15.0 / 16.0;
    if (idx == 13) return  7.0 / 16.0;
    if (idx == 14) return 13.0 / 16.0;
    return 5.0 / 16.0;
}

/* Where the cells of the mosaic are read: the ones of the strength it has now lie between the first and the second, by the last one */
vec2 pixSampleUV;
vec2 pixFineUV;
float pixFine = 0.0;

vec4 mosaic(vec2 shift)
{
    vec4 color = texture(u_sampler, clamp(pixSampleUV + shift, vec2(0.001), vec2(0.999)));

    return pixFine > 0.0 ? mix(color, texture(u_sampler, clamp(pixFineUV + shift, vec2(0.001), vec2(0.999))), pixFine) : color;
}

void main()
{
    vec2 uv = v_uv;
    float crtStr = clamp(u_crt.x, 0.0, 1.0);
    float crtMask = 1.0;

    /* 1. CRT Tube Curvature */
    if (crtStr > 0.0 && u_crt.y > 0.0)
    {
        vec2 centered = uv * 2.0 - 1.0;
        vec2 offset = centered.yx / mix(6.5, 2.2, clamp(u_crt.y, 0.0, 1.0));
        vec2 curved = centered + centered * offset * offset;
        /* The smallest curve is a big one already: it comes in little by little */
        float curveStr = crtStr * smoothstep(0.0, 0.1, u_crt.y);
        uv = mix(uv, curved * 0.5 + 0.5, curveStr);

        /* Soft rounded CRT bezel fade at outer edges */
        vec2 edgeDist = abs(uv * 2.0 - 1.0);
        float outOfBounds = step(1.0, max(edgeDist.x, edgeDist.y));
        float bezel = smoothstep(1.0, 0.965, edgeDist.x) * smoothstep(1.0, 0.965, edgeDist.y);
        crtMask = mix(1.0, bezel * (1.0 - outOfBounds), curveStr);
    }

    vec2 clampedUV = clamp(uv, vec2(0.001), vec2(0.999));

    /* 2. Digital Glitch (block displacement + slice tears + RGB channel split) */
    float glitchStr = clamp(u_glitch.x, 0.0, 1.0);
    vec2 sampleUV = clampedUV;
    float glitchRgbShift = 0.0;
    float glitchBlockStatic = 0.0;

    if (glitchStr > 0.0)
    {
        float tStep = floor(u_time * max(0.5, u_glitch.z) + u_seed * 7.3);
        float blocks = max(2.0, u_glitch.y);
        vec2 blockGrid = vec2(blocks * u_aspect * 0.5, blocks);
        vec2 blockId = floor(sampleUV * blockGrid);
        float blockRand = hash12(blockId + vec2(tStep * 13.7, tStep * 5.3));

        /* Horizontal tear slices */
        float sliceId = floor(sampleUV.y * blocks * 1.8);
        float sliceRand = hash12(vec2(sliceId, tStep * 19.1));

        if (blockRand > 1.0 - glitchStr * 0.42)
        {
            float shiftX = (hash12(blockId + vec2(tStep, 41.2)) - 0.5) * 0.16 * glitchStr;
            float shiftY = (hash12(blockId + vec2(tStep, 83.9)) - 0.5) * 0.04 * glitchStr;
            sampleUV = clamp(sampleUV + vec2(shiftX, shiftY), vec2(0.001), vec2(0.999));
            glitchRgbShift = (hash12(blockId + vec2(tStep, 17.5)) - 0.5) * 0.032 * glitchStr;
        }

        if (sliceRand > 1.0 - glitchStr * 0.25)
        {
            float tearX = (hash12(vec2(sliceId, tStep * 3.7)) - 0.5) * 0.12 * glitchStr;
            sampleUV.x = clamp(sampleUV.x + tearX, 0.001, 0.999);
            glitchRgbShift += 0.014 * glitchStr;
        }

        if (blockRand > 1.0 - glitchStr * 0.08)
        {
            glitchBlockStatic = hash12(floor(sampleUV / max(u_texelSize * 3.0, vec2(0.001))) + vec2(tStep));
        }
    }

    /* 3. Pixelate / Retro Mosaic + Bayer Dither + Color Quantization */
    float pixStr = clamp(u_pixelate.x, 0.0, 1.0);
    pixSampleUV = sampleUV;
    pixFineUV = sampleUV;
    vec2 pixCoord = sampleUV / max(u_texelSize, vec2(1.0e-5));

    if (pixStr > 0.0 && u_pixelate.y > 1.001)
    {
        vec2 screenSize = vec2(1.0) / max(u_texelSize, vec2(1.0e-5));
        float wholeCell = max(1.0, u_pixelate.y);
        /* How many times the whole cell is halved for the one of this strength. A grid of any size in between would lie in another place at each strength:
         * the two halvings around it, whose cells are one inside the other, are mixed */
        float halvings = (1.0 - log2(mix(1.0, wholeCell, pixStr)) / log2(wholeCell)) * ceil(log2(wholeCell));
        vec2 grid = max(vec2(1.0), min(screenSize, screenSize / wholeCell * exp2(floor(halvings))));

        pixCoord = floor(sampleUV * grid);
        pixSampleUV = clamp((pixCoord + 0.5) / grid, vec2(0.001), vec2(0.999));
        grid = min(grid * 2.0, screenSize);
        pixFineUV = clamp((floor(sampleUV * grid) + 0.5) / grid, vec2(0.001), vec2(0.999));
        pixFine = fract(halvings);
    }

    vec4 baseSample = mosaic(vec2(0.0));
    vec3 rgb = baseSample.rgb;

    /* Apply digital glitch RGB separation & occasional corrupted static */
    if (glitchStr > 0.0)
    {
        float baseSplit = 0.004 * glitchStr + abs(glitchRgbShift);
        rgb = vec3(mosaic(vec2(baseSplit, 0.0)).r, rgb.g, mosaic(vec2(-baseSplit, 0.0)).b);

        if (glitchBlockStatic > 0.001)
        {
            rgb = mix(rgb, vec3(glitchBlockStatic, 1.0 - glitchBlockStatic, step(0.5, glitchBlockStatic)), 0.35 * glitchStr);
        }
    }

    /* Retro Bayer 4x4 dithering & color quantization (PS1 / 8-bit look) */
    if (pixStr > 0.0)
    {
        float ditherAmt = clamp(u_pixelate.w, 0.0, 1.0) * pixStr;
        float colorLevels = u_pixelate.z;

        if (ditherAmt > 0.001)
        {
            float bayer = bayer4x4(pixCoord) - 0.5;
            float spread = colorLevels >= 2.0 ? (1.0 / colorLevels) : 0.12;
            rgb += bayer * spread * ditherAmt;
        }

        if (colorLevels >= 2.0)
        {
            float steps = max(2.0, floor(colorLevels));
            vec3 quantized = floor(clamp(rgb, 0.0, 1.0) * (steps - 1.0) + 0.5) / (steps - 1.0);
            rgb = mix(rgb, quantized, pixStr);
        }
    }

    /* 4. Comic Halftone & Spider-Verse Depth Mode (Ben-Day dots + CMYK print shift + shadow hatching) */
    float halfStr = clamp(u_halftone.x, 0.0, 1.0);
    if (halfStr > 0.0)
    {
        float depthMode = clamp(u_halftoneDepth.x, 0.0, 1.0);
        float cmykShift = clamp(u_halftoneComic.x, 0.0, 1.0);
        float hatchStr = clamp(u_halftoneComic.y, 0.0, 1.0);

        float coc = 1.0;
        float pixelDepth = 0.0;

        if (u_hasDepth > 0.5 && depthMode > 0.001)
        {
            pixelDepth = readLinearDepth(clampedUV);
            float focusDist = u_halftoneDepth.y;

            if (u_halftoneDepth.w > 0.001)
            {
                float c0 = readLinearDepth(vec2(0.5, 0.5));
                float c1 = readLinearDepth(vec2(0.49, 0.5));
                float c2 = readLinearDepth(vec2(0.51, 0.5));
                float c3 = readLinearDepth(vec2(0.5, 0.49));
                float c4 = readLinearDepth(vec2(0.5, 0.51));
                float centerDepth = (c0 * 2.0 + c1 + c2 + c3 + c4) / 6.0;
                focusDist = mix(focusDist, centerDepth, clamp(u_halftoneDepth.w, 0.0, 1.0));
            }

            float depthDiff = abs(pixelDepth - focusDist);
            float halfRange = max(0.002, u_halftoneDepth.z * 0.5);
            float outerRange = halfRange + max(0.015, u_halftoneDepth.z * 1.6 + 0.04);
            coc = smoothstep(halfRange, outerRange, depthDiff);
        }

        /* A. CMYK / Print Plate Misregistration in out-of-focus areas */
        vec3 comicRGB = rgb;
        if (cmykShift > 0.001 && depthMode > 0.001 && u_hasDepth > 0.5)
        {
            float shiftPx = cmykShift * depthMode * coc * 7.5 * u_halftoneComic.z;
            vec2 offC = vec2(-shiftPx,  shiftPx * 0.45) * u_texelSize;
            vec2 offM = vec2( shiftPx,  shiftPx * 0.35) * u_texelSize;
            vec2 offY = vec2( 0.0,     -shiftPx * 0.85) * u_texelSize;

            float rPlate = mosaic(offC).r;
            float gPlate = mosaic(offM).g;
            float bPlate = mosaic(offY).b;
            comicRGB = mix(comicRGB, vec3(rPlate, gPlate, bPlate), clamp(depthMode * coc * 0.92, 0.0, 1.0));
        }

        /* B. Rotated Ben-Day Halftone Dots (bold in out-of-focus background, crisp in-focus subject) */
        float rad = radians(u_halftone.z);
        mat2 rot = mat2(cos(rad), -sin(rad), sin(rad), cos(rad));
        float baseScale = max(20.0, u_halftone.y);
        float dynamicScale = mix(baseScale, baseScale * mix(1.25, 0.65, coc), depthMode);
        vec2 p = rot * (vec2(clampedUV.x * u_aspect, clampedUV.y) * dynamicScale);
        vec2 cell = fract(p) - 0.5;
        float dist = length(cell);

        float luma = dot(comicRGB, vec3(0.299, 0.587, 0.114));
        float dotWeight = mix(1.0, 0.14 + 0.96 * coc, depthMode);
        float dotRadius = sqrt(clamp(1.0 - luma, 0.0, 1.0)) * 0.58 * dotWeight;
        float inkDot = 1.0 - smoothstep(dotRadius - 0.08, dotRadius + 0.08, dist);

        /* Bright Spider-Verse highlight dots in out-of-focus bright areas */
        float brightDotRadius = sqrt(clamp(luma - 0.52, 0.0, 0.48) * 1.9) * 0.50 * coc * depthMode;
        float brightDot = 1.0 - smoothstep(brightDotRadius - 0.08, brightDotRadius + 0.08, dist);

        vec3 paperColor = mix(comicRGB, min(comicRGB * 1.15 + 0.05, vec3(1.0)), 0.42 * dotWeight);
        vec3 inkColor = comicRGB * 0.16;
        vec3 halftoneRGB = mix(paperColor, inkColor, inkDot * dotWeight);
        halftoneRGB = mix(halftoneRGB, min(comicRGB * 1.32 + 0.14, vec3(1.0)), brightDot * 0.72);

        /* C. Diagonal Comic Shadow Hatching (///) + Depth Silhouette Ink Lines */
        if (hatchStr > 0.001)
        {
            float hatchMask = smoothstep(0.42, 0.12, luma);
            float linePhase = sin((p.x + p.y) * 6.2831853 * 0.75);
            float hatchLines = smoothstep(0.55, 0.85, linePhase) * hatchMask;
            halftoneRGB = mix(halftoneRGB, halftoneRGB * 0.18, hatchLines * hatchStr * 0.78);

            if (u_hasDepth > 0.5)
            {
                float dL = readLinearDepth(clampedUV - vec2(u_texelSize.x * 1.5 * u_halftoneComic.z, 0.0));
                float dR = readLinearDepth(clampedUV + vec2(u_texelSize.x * 1.5 * u_halftoneComic.z, 0.0));
                float dD = readLinearDepth(clampedUV - vec2(0.0, u_texelSize.y * 1.5 * u_halftoneComic.z));
                float dU = readLinearDepth(clampedUV + vec2(0.0, u_texelSize.y * 1.5 * u_halftoneComic.z));
                float depthEdge = smoothstep(0.025, 0.08, abs(dR - dL) + abs(dU - dD));
                halftoneRGB = mix(halftoneRGB, vec3(0.04, 0.03, 0.06), depthEdge * hatchStr * 0.75);
            }
        }

        rgb = mix(rgb, halftoneRGB, halfStr);
    }

    /* 5. Anime Speedlines (color-preserving radial kinetic lines around borders) */
    float speedStr = clamp(u_speedlines.x, 0.0, 1.0);
    if (speedStr > 0.0)
    {
        vec2 delta = clampedUV - vec2(0.5);
        vec2 aspectDelta = vec2(delta.x * u_aspect, delta.y);
        float dist = length(aspectDelta);
        vec2 dir = dist > 1.0e-5 ? aspectDelta / dist : vec2(1.0, 0.0);

        float animSeed = floor(u_time * max(1.0, u_speedlines.w) * 2.0 + u_seed * 11.3) * 0.37;
        float density = max(8.0, u_speedlines.y);
        float n1 = valueNoise(dir * density + vec2(animSeed * 9.7, -animSeed * 5.3));
        float n2 = valueNoise(dir * (density * 2.3) - vec2(animSeed * 13.1, animSeed * 7.9));
        float rayProfile = n1 * 0.55 + n2 * 0.45;

        float clearR = clamp(u_speedlines.z, 0.0, 1.0) * 0.85;
        float radialMask = smoothstep(clearR, clearR + 0.38, dist + (rayProfile - 0.5) * 0.32);
        float lineSharp = smoothstep(0.60, 0.80, rayProfile) * radialMask;

        rgb = mix(rgb, u_speedlinesColor, clamp(lineSharp * speedStr, 0.0, 1.0));
    }

    /* 6. CRT Scanlines, Phosphor Grille & Bezel */
    if (crtStr > 0.0)
    {
        float scanAmt = clamp(u_crt.z, 0.0, 1.0);
        if (scanAmt > 0.001)
        {
            float screenY = clampedUV.y / max(u_texelSize.y * u_crt.w, 1.0e-5);
            float scanWave = 0.5 + 0.5 * sin(screenY * 3.14159265);
            float scanDarken = mix(1.0, 0.62 + 0.38 * scanWave, scanAmt * crtStr);

            float screenX = clampedUV.x / max(u_texelSize.x * u_crt.w, 1.0e-5);
            float subpixel = mod(floor(screenX), 3.0);
            vec3 grille = subpixel < 0.5 ? vec3(1.06, 0.96, 0.96)
                : (subpixel < 1.5 ? vec3(0.96, 1.06, 0.96) : vec3(0.96, 0.96, 1.06));

            rgb *= scanDarken * mix(vec3(1.0), grille, scanAmt * crtStr * 0.65);
        }

        rgb *= crtMask;
    }

    fragColor = vec4(clamp(rgb, 0.0, 1.0), baseSample.a);
}
