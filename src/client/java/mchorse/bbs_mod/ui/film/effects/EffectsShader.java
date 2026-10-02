package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;
import java.util.Map;

public class EffectsShader
{
    private static final String VERT = """
            #version 150

            in vec2 a_pos;
            in vec2 a_uv;
            out vec2 v_uv;

            void main()
            {
                v_uv = a_uv;
                gl_Position = vec4(a_pos, 0.0, 1.0);
            }
            """;

    private static final String FRAG = """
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

                /* 5. Chromatic Aberration RGB split */
                vec2 uvRed = distortedUV;
                vec2 uvGreen = distortedUV;
                vec2 uvBlue = distortedUV;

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
                    vec2 redDir = normalize(mix(splitDir, splitDir + perp * 0.5, spectrum));
                    vec2 blueDir = normalize(mix(-splitDir, -splitDir + perp * 0.5, spectrum));
                    vec2 greenDir = greenAmount > 1.0e-6 ? perp : vec2(0.0);

                    uvRed = clamp(distortedUV + redDir * amount * redScale, 0.0, 1.0);
                    uvBlue = clamp(distortedUV + blueDir * amount * blueScale, 0.0, 1.0);
                    uvGreen = clamp(distortedUV + greenDir * amount * greenAmount, 0.0, 1.0);
                }

                float r = texture(u_sampler, uvRed).r;
                float g = texture(u_sampler, uvGreen).g;
                float b = texture(u_sampler, uvBlue).b;
                vec3 rgb = vec3(r, g, b);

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
            """;

    private static boolean initialized;
    private static boolean failed;
    private static int program;
    private static int vao;
    private static int vbo;
    private static Texture tempTex;

    private static int uSampler, uVigStr, uVigSmooth, uVigColor;
    private static int uBrightness, uContrast, uSaturation, uHue, uLift, uGamma, uGain;
    private static int uGrainStr, uGrainSize, uGrainSeed;
    private static int uAberration, uAberrationAngle, uAberrationDirectional, uAberrationRadius, uAberrationHardness;
    private static int uAberrationBalance, uAberrationCenter, uAberrationGreen, uAberrationSpectrum;
    private static int uVHS, uLensDistortion, uLensRadiusX, uLensRadiusY, uLensHardness, uLensSharpen;
    private static int uVintage, uRadialBlur, uRain, uDust, uLightLeak, uHeatStrength, uHeatSpeed, uHeatScale, uTime;

    private static void init()
    {
        if (initialized) return;

        int vs = compileShader(GL20.GL_VERTEX_SHADER, VERT);
        int fs = compileShader(GL20.GL_FRAGMENT_SHADER, FRAG);

        if (vs == 0 || fs == 0)
        {
            failed = true;
            return;
        }

        program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vs);
        GL20.glAttachShader(program, fs);
        GL20.glBindAttribLocation(program, 0, "a_pos");
        GL20.glBindAttribLocation(program, 1, "a_uv");
        GL20.glLinkProgram(program);

        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);

        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
        {
            failed = true;
            return;
        }

        uSampler = GL20.glGetUniformLocation(program, "u_sampler");
        uVigStr = GL20.glGetUniformLocation(program, "u_vigStr");
        uVigSmooth = GL20.glGetUniformLocation(program, "u_vigSmooth");
        uVigColor = GL20.glGetUniformLocation(program, "u_vigColor");
        uBrightness = GL20.glGetUniformLocation(program, "u_brightness");
        uContrast = GL20.glGetUniformLocation(program, "u_contrast");
        uSaturation = GL20.glGetUniformLocation(program, "u_saturation");
        uHue = GL20.glGetUniformLocation(program, "u_hue");
        uLift = GL20.glGetUniformLocation(program, "u_lift");
        uGamma = GL20.glGetUniformLocation(program, "u_gamma");
        uGain = GL20.glGetUniformLocation(program, "u_gain");
        uGrainStr = GL20.glGetUniformLocation(program, "u_grainStr");
        uGrainSize = GL20.glGetUniformLocation(program, "u_grainSize");
        uGrainSeed = GL20.glGetUniformLocation(program, "u_grainSeed");
        uAberration = GL20.glGetUniformLocation(program, "u_aberration");
        uAberrationAngle = GL20.glGetUniformLocation(program, "u_aberrationAngle");
        uAberrationDirectional = GL20.glGetUniformLocation(program, "u_aberrationDirectional");
        uAberrationRadius = GL20.glGetUniformLocation(program, "u_aberrationRadius");
        uAberrationHardness = GL20.glGetUniformLocation(program, "u_aberrationHardness");
        uAberrationBalance = GL20.glGetUniformLocation(program, "u_aberrationBalance");
        uAberrationCenter = GL20.glGetUniformLocation(program, "u_aberrationCenter");
        uAberrationGreen = GL20.glGetUniformLocation(program, "u_aberrationGreen");
        uAberrationSpectrum = GL20.glGetUniformLocation(program, "u_aberrationSpectrum");
        uVHS = GL20.glGetUniformLocation(program, "u_vhs");
        uLensDistortion = GL20.glGetUniformLocation(program, "u_lensDistortion");
        uLensRadiusX = GL20.glGetUniformLocation(program, "u_lensRadiusX");
        uLensRadiusY = GL20.glGetUniformLocation(program, "u_lensRadiusY");
        uLensHardness = GL20.glGetUniformLocation(program, "u_lensHardness");
        uLensSharpen = GL20.glGetUniformLocation(program, "u_lensSharpen");
        uVintage = GL20.glGetUniformLocation(program, "u_vintage");
        uRadialBlur = GL20.glGetUniformLocation(program, "u_radialBlur");
        uRain = GL20.glGetUniformLocation(program, "u_rain");
        uDust = GL20.glGetUniformLocation(program, "u_dust");
        uLightLeak = GL20.glGetUniformLocation(program, "u_lightLeak");
        uHeatStrength = GL20.glGetUniformLocation(program, "u_heatStrength");
        uHeatSpeed = GL20.glGetUniformLocation(program, "u_heatSpeed");
        uHeatScale = GL20.glGetUniformLocation(program, "u_heatScale");
        uTime = GL20.glGetUniformLocation(program, "u_time");

        float[] quad = new float[] {
            -1F, -1F,  0F, 0F,
             1F, -1F,  1F, 0F,
             1F,  1F,  1F, 1F,
            -1F, -1F,  0F, 0F,
             1F,  1F,  1F, 1F,
            -1F,  1F,  0F, 1F,
        };

        FloatBuffer buffer = MemoryUtil.memAllocFloat(quad.length);
        buffer.put(quad).flip();

        vao = GL30.glGenVertexArrays();
        vbo = GL15.glGenBuffers();

        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buffer, GL15.GL_STATIC_DRAW);

        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 0L);

        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 2L * Float.BYTES);

        GL30.glBindVertexArray(0);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);

        MemoryUtil.memFree(buffer);

        initialized = true;
    }

    private static int compileShader(int type, String src)
    {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, src);
        GL20.glCompileShader(id);

        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
        {
            GL20.glDeleteShader(id);
            return 0;
        }

        return id;
    }

    public static boolean apply(Map<String, Double> values, Map<String, Integer> colorValues)
    {
        if ((values == null || values.isEmpty()) && (colorValues == null || colorValues.isEmpty()))
        {
            return false;
        }

        /* Check if any shader effect is active */
        boolean hasAberration = values != null && (values.containsKey(EffectsClip.ABERRATION_STRENGTH) || values.containsKey(EffectsClip.ABERRATION_ANGLE));
        boolean hasLens = values != null && (values.containsKey(EffectsClip.LENS_DISTORTION) || values.containsKey(EffectsClip.LENS_RADIUS_X));
        boolean hasGrade = values != null && (values.containsKey(EffectsClip.GRADE_BRIGHTNESS) || values.containsKey(EffectsClip.GRADE_CONTRAST)
            || values.containsKey(EffectsClip.GRADE_SATURATION) || values.containsKey(EffectsClip.GRADE_HUE));
        boolean hasGradeColor = colorValues != null && (colorValues.containsKey(EffectsClip.GRADE_LIFT) || colorValues.containsKey(EffectsClip.GRADE_GAMMA) || colorValues.containsKey(EffectsClip.GRADE_GAIN));
        boolean hasVig = (values != null && values.containsKey(EffectsClip.VIGNETTE_STRENGTH)) || (colorValues != null && colorValues.containsKey(EffectsClip.VIGNETTE_COLOR));
        boolean hasGrain = values != null && values.containsKey(EffectsClip.GRAIN_STRENGTH);
        boolean hasVHS = values != null && values.containsKey(EffectsClip.VHS_STRENGTH);
        boolean hasVintage = values != null && (values.containsKey(EffectsClip.VINTAGE_STRENGTH) || values.containsKey(EffectsClip.VINTAGE_DUST));
        boolean hasBlur = values != null && values.containsKey(EffectsClip.BLUR_RADIAL);
        boolean hasRain = values != null && values.containsKey(EffectsClip.RAIN_STRENGTH);
        boolean hasHeat = values != null && values.containsKey(EffectsClip.HEAT_STRENGTH);
        boolean hasLightLeak = values != null && values.containsKey(EffectsClip.LIGHT_LEAK_STRENGTH);

        if (!hasAberration && !hasLens && !hasGrade && !hasGradeColor && !hasVig && !hasGrain && !hasVHS && !hasVintage && !hasBlur && !hasRain && !hasHeat && !hasLightLeak)
        {
            return false;
        }

        init();

        if (failed || program == 0)
        {
            return false;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer fb = mc.getFramebuffer();
        int fbW = fb.textureWidth;
        int fbH = fb.textureHeight;

        if (tempTex == null)
        {
            tempTex = new Texture();
            tempTex.setFormat(TextureFormat.RGB_U8);
            tempTex.setFilter(GL11.GL_LINEAR);
            tempTex.setWrap(GL12.GL_CLAMP_TO_EDGE);
        }

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
        tempTex.bind();

        if (tempTex.width != fbW || tempTex.height != fbH)
        {
            tempTex.setSize(fbW, fbH);
        }

        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, fbW, fbH);
        tempTex.unbind();
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);

        GL20.glUseProgram(program);

        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        tempTex.bind();
        GL20.glUniform1i(uSampler, 0);

        float time = (System.currentTimeMillis() % 1000000L) / 1000.0F;
        GL20.glUniform1f(uTime, time);

        /* Vignette */
        float vigStr = values != null && values.containsKey(EffectsClip.VIGNETTE_STRENGTH) ? values.get(EffectsClip.VIGNETTE_STRENGTH).floatValue() : 0F;
        float vigSmooth = values != null && values.containsKey(EffectsClip.VIGNETTE_SMOOTHNESS) ? values.get(EffectsClip.VIGNETTE_SMOOTHNESS).floatValue() : 0.5F;
        int vigColor = colorValues != null && colorValues.containsKey(EffectsClip.VIGNETTE_COLOR) ? colorValues.get(EffectsClip.VIGNETTE_COLOR) : 0xFF000000;
        GL20.glUniform1f(uVigStr, vigStr);
        GL20.glUniform1f(uVigSmooth, vigSmooth);
        GL20.glUniform3f(uVigColor, ((vigColor >> 16) & 0xFF) / 255F, ((vigColor >> 8) & 0xFF) / 255F, (vigColor & 0xFF) / 255F);

        /* Color Grade */
        GL20.glUniform1f(uBrightness, values != null && values.containsKey(EffectsClip.GRADE_BRIGHTNESS) ? values.get(EffectsClip.GRADE_BRIGHTNESS).floatValue() : 0F);
        GL20.glUniform1f(uContrast, values != null && values.containsKey(EffectsClip.GRADE_CONTRAST) ? values.get(EffectsClip.GRADE_CONTRAST).floatValue() : 0F);
        GL20.glUniform1f(uSaturation, values != null && values.containsKey(EffectsClip.GRADE_SATURATION) ? values.get(EffectsClip.GRADE_SATURATION).floatValue() : 0F);
        GL20.glUniform1f(uHue, values != null && values.containsKey(EffectsClip.GRADE_HUE) ? values.get(EffectsClip.GRADE_HUE).floatValue() : 0F);

        uploadColorUniform(uLift, colorValues, EffectsClip.GRADE_LIFT);
        uploadColorUniform(uGamma, colorValues, EffectsClip.GRADE_GAMMA);
        uploadColorUniform(uGain, colorValues, EffectsClip.GRADE_GAIN);

        /* Film Grain */
        float grainStr = values != null && values.containsKey(EffectsClip.GRAIN_STRENGTH) ? values.get(EffectsClip.GRAIN_STRENGTH).floatValue() : 0F;
        float grainSize = values != null && values.containsKey(EffectsClip.GRAIN_SIZE) ? values.get(EffectsClip.GRAIN_SIZE).floatValue() : 1F;
        GL20.glUniform1f(uGrainStr, grainStr);
        GL20.glUniform1f(uGrainSize, Math.max(1F, grainSize));
        GL20.glUniform1f(uGrainSeed, (System.nanoTime() & 0xFFFFL) / 65536.0F);

        /* Aberration */
        GL20.glUniform1f(uAberration, values != null && values.containsKey(EffectsClip.ABERRATION_STRENGTH) ? values.get(EffectsClip.ABERRATION_STRENGTH).floatValue() : 0F);
        GL20.glUniform1f(uAberrationAngle, values != null && values.containsKey(EffectsClip.ABERRATION_ANGLE) ? values.get(EffectsClip.ABERRATION_ANGLE).floatValue() : 0F);
        GL20.glUniform1f(uAberrationDirectional, values != null && values.containsKey(EffectsClip.ABERRATION_DIRECTIONAL) ? values.get(EffectsClip.ABERRATION_DIRECTIONAL).floatValue() : 0F);
        GL20.glUniform1f(uAberrationRadius, values != null && values.containsKey(EffectsClip.ABERRATION_RADIUS) ? values.get(EffectsClip.ABERRATION_RADIUS).floatValue() : 1F);
        GL20.glUniform1f(uAberrationHardness, values != null && values.containsKey(EffectsClip.ABERRATION_HARDNESS) ? values.get(EffectsClip.ABERRATION_HARDNESS).floatValue() : 1F);
        GL20.glUniform1f(uAberrationBalance, values != null && values.containsKey(EffectsClip.ABERRATION_BALANCE) ? values.get(EffectsClip.ABERRATION_BALANCE).floatValue() : 0F);
        GL20.glUniform2f(uAberrationCenter, 0.5F, 0.5F);
        GL20.glUniform1f(uAberrationGreen, values != null && values.containsKey(EffectsClip.ABERRATION_GREEN) ? values.get(EffectsClip.ABERRATION_GREEN).floatValue() : 0F);
        GL20.glUniform1f(uAberrationSpectrum, values != null && values.containsKey(EffectsClip.ABERRATION_SPECTRUM) ? values.get(EffectsClip.ABERRATION_SPECTRUM).floatValue() : 0F);

        /* Lens Distortion */
        GL20.glUniform1f(uLensDistortion, values != null && values.containsKey(EffectsClip.LENS_DISTORTION) ? values.get(EffectsClip.LENS_DISTORTION).floatValue() : 0F);
        GL20.glUniform1f(uLensRadiusX, values != null && values.containsKey(EffectsClip.LENS_RADIUS_X) ? values.get(EffectsClip.LENS_RADIUS_X).floatValue() : 1F);
        GL20.glUniform1f(uLensRadiusY, values != null && values.containsKey(EffectsClip.LENS_RADIUS_Y) ? values.get(EffectsClip.LENS_RADIUS_Y).floatValue() : 1F);
        GL20.glUniform1f(uLensHardness, values != null && values.containsKey(EffectsClip.LENS_HARDNESS) ? values.get(EffectsClip.LENS_HARDNESS).floatValue() : 1F);
        GL20.glUniform1f(uLensSharpen, values != null && values.containsKey(EffectsClip.LENS_SHARPEN) ? values.get(EffectsClip.LENS_SHARPEN).floatValue() : 0F);

        /* VHS, Vintage, Blur, Rain, Dust, Heat, Light Leak */
        GL20.glUniform1f(uVHS, values != null && values.containsKey(EffectsClip.VHS_STRENGTH) ? values.get(EffectsClip.VHS_STRENGTH).floatValue() : 0F);
        GL20.glUniform1f(uVintage, values != null && values.containsKey(EffectsClip.VINTAGE_STRENGTH) ? values.get(EffectsClip.VINTAGE_STRENGTH).floatValue() : 0F);
        GL20.glUniform1f(uRadialBlur, values != null && values.containsKey(EffectsClip.BLUR_RADIAL) ? values.get(EffectsClip.BLUR_RADIAL).floatValue() : 0F);
        GL20.glUniform1f(uRain, values != null && values.containsKey(EffectsClip.RAIN_STRENGTH) ? values.get(EffectsClip.RAIN_STRENGTH).floatValue() : 0F);
        GL20.glUniform1f(uDust, values != null && values.containsKey(EffectsClip.VINTAGE_DUST) ? values.get(EffectsClip.VINTAGE_DUST).floatValue() : 0F);
        GL20.glUniform1f(uLightLeak, values != null && values.containsKey(EffectsClip.LIGHT_LEAK_STRENGTH) ? values.get(EffectsClip.LIGHT_LEAK_STRENGTH).floatValue() : 0F);
        GL20.glUniform1f(uHeatStrength, values != null && values.containsKey(EffectsClip.HEAT_STRENGTH) ? values.get(EffectsClip.HEAT_STRENGTH).floatValue() : 0F);
        GL20.glUniform1f(uHeatSpeed, values != null && values.containsKey(EffectsClip.HEAT_SPEED) ? values.get(EffectsClip.HEAT_SPEED).floatValue() : 1F);
        GL20.glUniform1f(uHeatScale, values != null && values.containsKey(EffectsClip.HEAT_SCALE) ? values.get(EffectsClip.HEAT_SCALE).floatValue() : 10F);

        GlStateManager._disableDepthTest();
        GlStateManager._disableCull();
        GlStateManager._disableBlend();

        GL30.glBindVertexArray(vao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);

        GL20.glUseProgram(0);
        tempTex.unbind();

        GlStateManager._enableBlend();

        return true;
    }

    private static void uploadColorUniform(int location, Map<String, Integer> colorValues, String key)
    {
        if (location == -1) return;

        if (colorValues != null && colorValues.containsKey(key))
        {
            int c = colorValues.get(key);
            float r = ((c >> 16) & 0xFF) / 255F;
            float g = ((c >> 8) & 0xFF) / 255F;
            float b = (c & 0xFF) / 255F;
            GL20.glUniform3f(location, r, g, b);
        }
        else
        {
            GL20.glUniform3f(location, 0F, 0F, 0F);
        }
    }
}
