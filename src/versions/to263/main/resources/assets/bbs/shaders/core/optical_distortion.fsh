#version 150

in vec2 v_uv;
out vec4 fragColor;

uniform sampler2D u_sampler;
uniform float u_time;

/* Lens Distortion / Fisheye & Sharpen */
uniform float u_lensDistortion;
uniform float u_lensRadiusX;
uniform float u_lensRadiusY;
uniform float u_lensHardness;
uniform float u_lensSharpen;

/* Chromatic Aberration */
uniform float u_aberration;
uniform float u_aberrationAngle;
uniform float u_aberrationDirectional;
uniform float u_aberrationRadius;
uniform float u_aberrationHardness;
uniform float u_aberrationBalance;
uniform vec2 u_aberrationCenter;
uniform float u_aberrationGreen;
uniform float u_aberrationSpectrum;

/* Optical / Environmental UV effects */
uniform float u_vhs;
uniform float u_radialBlur;
uniform float u_rain;
uniform float u_heatStrength;
uniform float u_heatSpeed;
uniform float u_heatScale;

float hash(vec2 p)
{
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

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

float heatNoise(vec2 p)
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

float heatFbm(vec2 p)
{
    float value = 0.0;
    float amplitude = 0.5;
    float frequency = 1.0;

    for (int i = 0; i < 4; i++)
    {
        value += amplitude * heatNoise(p * frequency);
        frequency *= 2.0;
        amplitude *= 0.5;
    }

    return value;
}

void main()
{
    vec2 distortedUV = v_uv;
    float fisheyeMask = 0.0;

    /* 1. Fisheye / Lens Distortion */
    if (abs(u_lensDistortion) > 0.0 && (u_lensRadiusX > 0.001 || u_lensRadiusY > 0.001))
    {
        vec2 uvOffset = v_uv - vec2(0.5);
        float k = u_lensDistortion;
        float cornerRadius = 0.70710678;
        float radiusX = max(u_lensRadiusX * cornerRadius, 1.0e-6);
        float radiusY = max(u_lensRadiusY * cornerRadius, 1.0e-6);
        vec2 scaled = uvOffset / vec2(radiusX, radiusY);
        float rNorm = length(scaled);
        float localR2 = min(0.5, 0.5 * dot(scaled, scaled));
        float hardness = clamp(u_lensHardness, 0.0, 1.0);
        float feather = (1.0 - hardness) * 0.75;
        float lensMask = feather < 0.0001
            ? step(rNorm, 1.0)
            : 1.0 - smoothstep(max(0.0, 1.0 - feather), 1.0 + feather, rNorm);

        vec2 warpedUV = v_uv;

        if (k > 0.0)
        {
            float extent = min(0.5, max(radiusX, radiusY) * (1.0 + feather));
            float fitScale = max(1.0, extent * (1.0 + k * 0.5) / 0.5);
            vec2 raw = uvOffset * (1.0 + k * localR2) / fitScale;
            float box = max(abs(raw.x), abs(raw.y));

            if (box > 0.5)
            {
                raw *= 0.5 / box;
            }

            warpedUV = raw + vec2(0.5);
        }
        else
        {
            float scale = 1.0 / max(1.0 - k * localR2, 0.001);
            vec2 raw = uvOffset * scale;
            float box = max(abs(raw.x), abs(raw.y));

            if (box > 0.5)
            {
                raw *= 0.5 / box;
            }

            warpedUV = raw + vec2(0.5);
        }

        distortedUV = mix(v_uv, warpedUV, clamp(lensMask, 0.0, 1.0));
        fisheyeMask = lensMask;
    }

    /* 2. VHS Glitch horizontal jitter */
    if (u_vhs > 0.0)
    {
        float glitchNoise = hash(vec2(floor(distortedUV.y * 80.0), floor(u_time * 12.0)));
        if (glitchNoise > 0.95 - (u_vhs * 0.05))
        {
            distortedUV.x += sin(distortedUV.y * 30.0 + u_time * 10.0) * 0.02 * u_vhs;
        }
    }

    /* 3. Rain & Moisture Refraction */
    if (u_rain > 0.0)
    {
        vec2 rainUV = distortedUV * vec2(8.0, 4.5);
        rainUV.y += u_time * 1.2;
        vec2 cell = fract(rainUV) - vec2(0.5);
        vec2 id = floor(rainUV);
        float dropSeed = hash(id);
        if (dropSeed > 0.45)
        {
            float size = 0.22 * (0.4 + 0.6 * sin(u_time * 1.5 + dropSeed * 6.28));
            float d = length(cell);
            if (d < size)
            {
                distortedUV += cell * (size - d) * 1.5 * u_rain;
            }
        }
    }

    /* 4. Heat Wave Distortion */
    if (u_heatStrength > 0.0)
    {
        float heatTime = u_time * u_heatSpeed;
        vec2 distortCoord = distortedUV * u_heatScale + vec2(0.0, heatTime * 0.1);
        float noiseX = heatFbm(distortCoord + vec2(heatTime * 0.3, 0.0));
        float noiseY = heatFbm(distortCoord + vec2(0.0, heatTime * 0.2));
        vec2 heatOffset = (vec2(noiseX, noiseY) * 2.0 - 1.0) * u_heatStrength;
        distortedUV = clamp(distortedUV + heatOffset, 0.0, 1.0);
    }

    /* 5. Continuous Spectral Chromatic Aberration (7-tap smooth RGB dispersion) */
    vec4 baseSample = texture(u_sampler, distortedUV);
    vec3 rgb = baseSample.rgb;

    if (u_aberration > 0.0)
    {
        vec2 delta = distortedUV - u_aberrationCenter;
        float dist = length(delta);
        vec2 radialDir = dist > 1.0e-6 ? delta / dist : vec2(1.0, 0.0);
        float angle = radians(u_aberrationAngle);
        vec2 linearDir = vec2(cos(angle), sin(angle));
        vec2 splitDir = mix(radialDir, linearDir, clamp(u_aberrationDirectional, 0.0, 1.0));
        float splitLen = length(splitDir);

        splitDir = splitLen > 1.0e-6 ? splitDir / splitLen : radialDir;

        float cornerRadius = 0.70710678;
        float radius = max(u_aberrationRadius * cornerRadius, 1.0e-6);
        float rNorm = dist / radius;
        float hardness = clamp(u_aberrationHardness, 0.0, 1.0);
        float feather = (1.0 - hardness) * 0.75;
        float mask = 1.0;

        if (u_aberrationRadius < 0.999 || feather > 0.0001)
        {
            mask = feather < 0.0001
                ? step(rNorm, 1.0)
                : 1.0 - smoothstep(max(0.0, 1.0 - feather), 1.0 + feather, rNorm);
        }

        float amount = dist * dist * u_aberration * clamp(mask, 0.0, 1.0);
        float balance = clamp(u_aberrationBalance, -1.0, 1.0);
        float redScale = max(0.0, 1.0 + balance);
        float blueScale = max(0.0, 1.0 - balance);
        float spectrum = clamp(u_aberrationSpectrum, 0.0, 1.0);
        float green = max(0.0, u_aberrationGreen);
        float greenAmount = max(green, spectrum * 0.5);
        vec2 perp = vec2(-splitDir.y, splitDir.x);
        vec2 redShift = normalize(mix(splitDir, splitDir + perp * 0.5, spectrum)) * amount * redScale;
        vec2 blueShift = normalize(mix(-splitDir, -splitDir + perp * 0.5, spectrum)) * amount * blueScale;
        vec2 greenShift = greenAmount > 1.0e-6 ? perp * amount * greenAmount : vec2(0.0);

        vec3 acc = vec3(0.0);
        vec3 weightSum = vec3(0.0);

        for (int i = 0; i < 7; i++)
        {
            float t = float(i) / 6.0;
            vec3 w = vec3(max(1.0 - 2.0 * t, 0.0), 1.0 - abs(2.0 * t - 1.0), max(2.0 * t - 1.0, 0.0));
            vec2 sampleOffset = mix(redShift, blueShift, t) + greenShift * w.g;
            vec2 sampleUV = clamp(distortedUV + sampleOffset, 0.0, 1.0);

            acc += texture(u_sampler, sampleUV).rgb * w;
            weightSum += w;
        }

        rgb = acc / max(weightSum, vec3(1.0e-4));
    }

    /* 6. Radial Blur (20-tap IGN-jittered linear-space radial streak) */
    if (u_radialBlur > 0.0)
    {
        const int RADIAL_SAMPLES = 20;
        vec2 radialSpan = (distortedUV - vec2(0.5)) * clamp(u_radialBlur, 0.0, 1.0) * 0.24;
        float jitter = interleavedGradientNoise(gl_FragCoord.xy) - 0.5;
        vec3 acc = max(toLinear(rgb), vec3(0.0)) * 1.15;
        float weightSum = 1.15;

        for (int i = 0; i < RADIAL_SAMPLES; i++)
        {
            float normalized = ((float(i) + 0.5 + jitter) / float(RADIAL_SAMPLES)) * 2.0 - 1.0;
            float w = 1.0 - 0.65 * abs(normalized);
            vec2 sampleUV = clamp(distortedUV + radialSpan * normalized, vec2(0.0005), vec2(0.9995));
            vec3 sampleLin = max(toLinear(texture(u_sampler, sampleUV).rgb), vec3(0.0));

            acc += sampleLin * w;
            weightSum += w;
        }

        rgb = toSRGB(acc / max(1.0e-4, weightSum));
    }

    /* 7. Lens Sharpen: a radial center sharpen for a positive fisheye, whose center goes soft */
    if (u_lensSharpen > 0.0 && u_lensDistortion > 0.0)
    {
        vec2 pixel = 1.0 / vec2(textureSize(u_sampler, 0));
        vec3 neighbors = (texture(u_sampler, distortedUV + vec2(pixel.x, 0.0)).rgb
            + texture(u_sampler, distortedUV - vec2(pixel.x, 0.0)).rgb
            + texture(u_sampler, distortedUV + vec2(0.0, pixel.y)).rgb
            + texture(u_sampler, distortedUV - vec2(0.0, pixel.y)).rgb) * 0.25;
        vec3 sharp = rgb + (rgb - neighbors) * u_lensSharpen;
        float centerW = 1.0 - smoothstep(0.0, 0.85, length(v_uv - vec2(0.5)) / 0.70710678);
        float sharpenW = clamp(u_lensSharpen, 0.0, 2.0) * centerW * max(fisheyeMask, 0.0) * min(1.0, u_lensDistortion * 20.0);

        rgb = mix(rgb, sharp, clamp(sharpenW, 0.0, 1.0));
    }

    /* 8. VHS Scanlines */
    if (u_vhs > 0.0)
    {
        float scanline = sin(distortedUV.y * 300.0 - u_time * 15.0) * 0.08 * u_vhs;
        rgb -= vec3(scanline);
    }

    fragColor = vec4(clamp(rgb, 0.0, 1.0), baseSample.a);
}
