#version 150

in vec2 v_uv;
out vec4 fragColor;

uniform sampler2D u_sampler;

/* Vignette */
uniform float u_vigStr;
uniform float u_vigSmooth;
uniform vec3 u_vigColor;

/* Color grade */
uniform float u_brightness;
uniform float u_contrast;
uniform float u_saturation;
uniform float u_hue;
uniform vec3 u_lift;
uniform vec3 u_gamma;
uniform vec3 u_gain;

/* Film grain */
uniform float u_grainStr;
uniform float u_grainSize;
uniform float u_grainSeed;

/* Cinematic optical effects */
uniform float u_aberration;
uniform float u_aberrationAngle;
uniform float u_aberrationDirectional;
uniform float u_aberrationRadius;
uniform float u_aberrationHardness;
uniform float u_aberrationBalance;
uniform vec2 u_aberrationCenter;
uniform float u_aberrationGreen;
uniform float u_aberrationSpectrum;
uniform float u_vhs;
uniform float u_lensDistortion;
uniform float u_lensRadiusX;
uniform float u_lensRadiusY;
uniform float u_lensHardness;
uniform float u_lensSharpen;
uniform float u_vintage;
uniform float u_radialBlur;
uniform float u_rain;
uniform float u_dust;
uniform float u_lightLeak;
uniform float u_heatStrength;
uniform float u_heatSpeed;
uniform float u_heatScale;
uniform float u_time;

vec3 rgb2hsl(vec3 c)
{
    float maxC = max(c.r, max(c.g, c.b));
    float minC = min(c.r, min(c.g, c.b));
    float delta = maxC - minC;
    float l = (maxC + minC) * 0.5;
    float s = delta < 1e-5 ? 0.0 : delta / (1.0 - abs(2.0 * l - 1.0));
    float h = 0.0;
    if (delta > 1e-5)
    {
        if      (maxC == c.r) h = mod((c.g - c.b) / delta, 6.0) / 6.0;
        else if (maxC == c.g) h = ((c.b - c.r) / delta + 2.0) / 6.0;
        else                  h = ((c.r - c.g) / delta + 4.0) / 6.0;
    }
    return vec3(h, s, l);
}

vec3 hsl2rgb(vec3 c)
{
    float h = c.x, s = c.y, l = c.z;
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
    float lensMask = 0.0;

    /* 1. Fisheye / Lens Distortion */
    if (abs(u_lensDistortion) > 0.001 && (u_lensRadiusX > 0.001 || u_lensRadiusY > 0.001))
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

        if (feather < 0.0001)
        {
            lensMask = step(rNorm, 1.0);
        }
        else
        {
            lensMask = 1.0 - smoothstep(max(0.0, 1.0 - feather), 1.0 + feather, rNorm);
        }

        vec2 passthroughUV = v_uv;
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

        distortedUV = mix(passthroughUV, warpedUV, clamp(lensMask, 0.0, 1.0));
    }

    /* 2. VHS Glitch horizontal jitter */
    if (u_vhs > 0.001)
    {
        float glitchNoise = hash(vec2(floor(distortedUV.y * 80.0), floor(u_time * 12.0)));
        if (glitchNoise > 0.95 - (u_vhs * 0.05))
        {
            distortedUV.x += sin(distortedUV.y * 30.0 + u_time * 10.0) * 0.02 * u_vhs;
        }
    }

    /* 3. Rain & Moisture Refraction */
    if (u_rain > 0.001)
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
    if (u_heatStrength > 0.001)
    {
        float heatTime = u_time * u_heatSpeed;
        vec2 distortCoord = distortedUV * u_heatScale + vec2(0.0, heatTime * 0.1);
        float noiseX = heatFbm(distortCoord + vec2(heatTime * 0.3, 0.0));
        float noiseY = heatFbm(distortCoord + vec2(0.0, heatTime * 0.2));
        vec2 heatOffset = (vec2(noiseX, noiseY) * 2.0 - 1.0) * u_heatStrength;
        distortedUV = clamp(distortedUV + heatOffset, 0.0, 1.0);
    }

    /* 5. Continuous Spectral Chromatic Aberration (7-tap smooth RGB dispersion) */
    vec3 rgb = texture(u_sampler, distortedUV).rgb;

    if (u_aberration > 0.001)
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
            if (feather < 0.0001)
            {
                mask = step(rNorm, 1.0);
            }
            else
            {
                mask = 1.0 - smoothstep(max(0.0, 1.0 - feather), 1.0 + feather, rNorm);
            }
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

    /* 6. Radial Blur */
    if (u_radialBlur > 0.001)
    {
        vec2 blurDir = (distortedUV - vec2(0.5)) * u_radialBlur * 0.12;
        vec3 blurRGB = vec3(0.0);
        blurRGB += texture(u_sampler, clamp(distortedUV - blurDir * 2.0, 0.0, 1.0)).rgb;
        blurRGB += texture(u_sampler, clamp(distortedUV - blurDir, 0.0, 1.0)).rgb;
        blurRGB += rgb;
        blurRGB += texture(u_sampler, clamp(distortedUV + blurDir, 0.0, 1.0)).rgb;
        blurRGB += texture(u_sampler, clamp(distortedUV + blurDir * 2.0, 0.0, 1.0)).rgb;
        rgb = blurRGB / 5.0;
    }

    /* 7. Lift / Gamma / Gain */
    if (u_lensSharpen > 0.001)
    {
        vec2 pixel = 1.0 / vec2(textureSize(u_sampler, 0));
        vec3 neighbors = (texture(u_sampler, distortedUV + vec2(pixel.x, 0.0)).rgb
            + texture(u_sampler, distortedUV - vec2(pixel.x, 0.0)).rgb
            + texture(u_sampler, distortedUV + vec2(0.0, pixel.y)).rgb
            + texture(u_sampler, distortedUV - vec2(0.0, pixel.y)).rgb) * 0.25;
        rgb += (rgb - neighbors) * u_lensSharpen;
    }

    rgb = rgb * (vec3(1.0) + u_gain);
    rgb = sign(rgb) * pow(max(abs(rgb), vec3(1e-4)), max(vec3(1e-4), vec3(1.0) / (vec3(1.0) + u_gamma)));
    rgb = rgb + u_lift;

    /* 8. Brightness and Contrast */
    rgb = rgb + u_brightness;
    rgb = vec3(0.5) + (1.0 + u_contrast) * (rgb - vec3(0.5));

    /* 9. Saturation */
    float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
    rgb = mix(vec3(luma), rgb, 1.0 + u_saturation);

    /* 10. Hue Shift */
    if (abs(u_hue) > 0.01)
    {
        vec3 hsl = rgb2hsl(rgb);
        hsl.x = fract(hsl.x + u_hue / 360.0);
        rgb = hsl2rgb(hsl);
    }

    /* 11. Radial Smooth Vignette */
    if (u_vigStr > 0.001)
    {
        vec2 uv = v_uv - vec2(0.5);
        float dist = length(uv) * 2.0 / sqrt(2.0);
        float inner = max(0.0, 1.0 - u_vigSmooth);
        float alpha = smoothstep(inner, 1.0, dist) * u_vigStr;
        rgb = mix(rgb, u_vigColor, clamp(alpha, 0.0, 1.0));
    }

    /* 12. Film Grain */
    if (u_grainStr > 0.001)
    {
        vec2 texSize = vec2(textureSize(u_sampler, 0));
        vec2 grainUV = floor(v_uv * texSize / max(1.0, u_grainSize));
        float noise = hash(grainUV + vec2(u_grainSeed));
        rgb += (noise - 0.5) * u_grainStr * 2.0;
    }

    /* 13. Vintage Flicker & Scratches */
    if (u_vintage > 0.001)
    {
        float flicker = sin(u_time * 73.0) * cos(u_time * 59.0) * 0.07 * u_vintage;
        rgb += vec3(flicker);

        float scratchX = hash(vec2(floor(distortedUV.x * 250.0), floor(u_time * 16.0)));
        if (scratchX > 0.993)
        {
            rgb *= mix(1.0, 0.45, u_vintage);
        }
    }

    /* 14. VHS Scanlines */
    if (u_vhs > 0.001)
    {
        float scanline = sin(distortedUV.y * 300.0 - u_time * 15.0) * 0.08 * u_vhs;
        rgb -= vec3(scanline);
    }

    /* 15. Light Leak */
    if (u_lightLeak > 0.001)
    {
        float leakPulse = 0.7 + 0.3 * sin(u_time * 1.8);
        float leakGrad = smoothstep(1.3, 0.0, length(distortedUV - vec2(0.0, 0.3)));
        vec3 leakColor = vec3(0.95, 0.48, 0.12) * leakGrad * leakPulse * u_lightLeak;
        rgb += leakColor;
    }

    /* 16. Dust & Projector Specks */
    if (u_dust > 0.001)
    {
        float dustTime = floor(u_time * 12.0);
        for (int i = 0; i < 3; i++)
        {
            vec2 randPos = vec2(hash(vec2(dustTime, float(i) * 15.3)), hash(vec2(dustTime, float(i) * 31.7)));
            float spawnProb = hash(vec2(dustTime, float(i) * 7.9));
            if (spawnProb < u_dust)
            {
                vec2 diff = distortedUV - randPos;
                diff.x *= 1.77;
                if (length(diff) < 0.006 * u_dust)
                {
                    rgb = mix(rgb, vec3(1.0), 0.95);
                }
            }
        }
    }

    fragColor = vec4(clamp(rgb, 0.0, 1.0), texture(u_sampler, distortedUV).a);
}
