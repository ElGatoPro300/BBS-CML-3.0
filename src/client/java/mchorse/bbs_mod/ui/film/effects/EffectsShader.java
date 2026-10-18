package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryUtil;

import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public class EffectsShader
{
    private boolean initialized;
    private boolean failed;
    private int program;
    private int vao;
    private int vbo;
    private Texture tempTex;

    private int uSampler, uVigStr, uVigSmooth, uVigColor;
    private int uBrightness, uContrast, uSaturation, uHue, uLift, uGamma, uGain;
    private int uGrainStr, uGrainSize, uGrainSeed;
    private int uAberration, uAberrationAngle, uAberrationDirectional, uAberrationRadius, uAberrationHardness;
    private int uAberrationBalance, uAberrationCenter, uAberrationGreen, uAberrationSpectrum;
    private int uVHS, uLensDistortion, uLensRadiusX, uLensRadiusY, uLensHardness, uLensSharpen;
    private int uVintage, uRadialBlur, uRain, uDust, uLightLeak, uHeatStrength, uHeatSpeed, uHeatScale, uTime;

    private void init()
    {
        if (this.initialized || this.failed)
        {
            return;
        }

        int vs = this.compileShader(GL20.GL_VERTEX_SHADER, this.source("scene_effects.vsh"));
        int fs = this.compileShader(GL20.GL_FRAGMENT_SHADER, this.source("scene_effects.fsh"));

        if (vs == 0 || fs == 0)
        {
            if (vs != 0)
            {
                GL20.glDeleteShader(vs);
            }
            if (fs != 0)
            {
                GL20.glDeleteShader(fs);
            }
            this.delete();
            this.failed = true;
            return;
        }

        this.program = GL20.glCreateProgram();
        GL20.glAttachShader(this.program, vs);
        GL20.glAttachShader(this.program, fs);
        GL20.glBindAttribLocation(this.program, 0, "a_pos");
        GL20.glBindAttribLocation(this.program, 1, "a_uv");
        GL20.glLinkProgram(this.program);

        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);

        if (GL20.glGetProgrami(this.program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
        {
            LoggerFactory.getLogger(EffectsShader.class).error("Scene effect shader link failed: {}", GL20.glGetProgramInfoLog(this.program));
            this.delete();
            this.failed = true;
            return;
        }

        this.uSampler = GL20.glGetUniformLocation(this.program, "u_sampler");
        this.uVigStr = GL20.glGetUniformLocation(this.program, "u_vigStr");
        this.uVigSmooth = GL20.glGetUniformLocation(this.program, "u_vigSmooth");
        this.uVigColor = GL20.glGetUniformLocation(this.program, "u_vigColor");
        this.uBrightness = GL20.glGetUniformLocation(this.program, "u_brightness");
        this.uContrast = GL20.glGetUniformLocation(this.program, "u_contrast");
        this.uSaturation = GL20.glGetUniformLocation(this.program, "u_saturation");
        this.uHue = GL20.glGetUniformLocation(this.program, "u_hue");
        this.uLift = GL20.glGetUniformLocation(this.program, "u_lift");
        this.uGamma = GL20.glGetUniformLocation(this.program, "u_gamma");
        this.uGain = GL20.glGetUniformLocation(this.program, "u_gain");
        this.uGrainStr = GL20.glGetUniformLocation(this.program, "u_grainStr");
        this.uGrainSize = GL20.glGetUniformLocation(this.program, "u_grainSize");
        this.uGrainSeed = GL20.glGetUniformLocation(this.program, "u_grainSeed");
        this.uAberration = GL20.glGetUniformLocation(this.program, "u_aberration");
        this.uAberrationAngle = GL20.glGetUniformLocation(this.program, "u_aberrationAngle");
        this.uAberrationDirectional = GL20.glGetUniformLocation(this.program, "u_aberrationDirectional");
        this.uAberrationRadius = GL20.glGetUniformLocation(this.program, "u_aberrationRadius");
        this.uAberrationHardness = GL20.glGetUniformLocation(this.program, "u_aberrationHardness");
        this.uAberrationBalance = GL20.glGetUniformLocation(this.program, "u_aberrationBalance");
        this.uAberrationCenter = GL20.glGetUniformLocation(this.program, "u_aberrationCenter");
        this.uAberrationGreen = GL20.glGetUniformLocation(this.program, "u_aberrationGreen");
        this.uAberrationSpectrum = GL20.glGetUniformLocation(this.program, "u_aberrationSpectrum");
        this.uVHS = GL20.glGetUniformLocation(this.program, "u_vhs");
        this.uLensDistortion = GL20.glGetUniformLocation(this.program, "u_lensDistortion");
        this.uLensRadiusX = GL20.glGetUniformLocation(this.program, "u_lensRadiusX");
        this.uLensRadiusY = GL20.glGetUniformLocation(this.program, "u_lensRadiusY");
        this.uLensHardness = GL20.glGetUniformLocation(this.program, "u_lensHardness");
        this.uLensSharpen = GL20.glGetUniformLocation(this.program, "u_lensSharpen");
        this.uVintage = GL20.glGetUniformLocation(this.program, "u_vintage");
        this.uRadialBlur = GL20.glGetUniformLocation(this.program, "u_radialBlur");
        this.uRain = GL20.glGetUniformLocation(this.program, "u_rain");
        this.uDust = GL20.glGetUniformLocation(this.program, "u_dust");
        this.uLightLeak = GL20.glGetUniformLocation(this.program, "u_lightLeak");
        this.uHeatStrength = GL20.glGetUniformLocation(this.program, "u_heatStrength");
        this.uHeatSpeed = GL20.glGetUniformLocation(this.program, "u_heatSpeed");
        this.uHeatScale = GL20.glGetUniformLocation(this.program, "u_heatScale");
        this.uTime = GL20.glGetUniformLocation(this.program, "u_time");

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

        this.vao = GL30.glGenVertexArrays();
        this.vbo = GL15.glGenBuffers();

        GL30.glBindVertexArray(this.vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buffer, GL15.GL_STATIC_DRAW);

        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 0L);

        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 4 * Float.BYTES, 2L * Float.BYTES);

        GL30.glBindVertexArray(0);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);

        MemoryUtil.memFree(buffer);

        this.initialized = true;
    }

    private int compileShader(int type, String src)
    {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, src);
        GL20.glCompileShader(id);

        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
        {
            LoggerFactory.getLogger(EffectsShader.class).error("Scene effect shader compilation failed: {}", GL20.glGetShaderInfoLog(id));
            GL20.glDeleteShader(id);
            return 0;
        }

        return id;
    }

    public boolean apply(Map<String, Double> values, Map<String, Integer> colorValues)
    {
        if (values == null)
        {
            values = Map.of();
        }
        if ((values == null || values.isEmpty()) && (colorValues == null || colorValues.isEmpty()))
        {
            return false;
        }

        boolean active = false;
        for (String id : List.of(EffectsClip.ABERRATION_STRENGTH, EffectsClip.LENS_DISTORTION,
            EffectsClip.LENS_SHARPEN, EffectsClip.GRADE_BRIGHTNESS, EffectsClip.GRADE_CONTRAST,
            EffectsClip.GRADE_SATURATION, EffectsClip.GRADE_HUE, EffectsClip.VIGNETTE_STRENGTH,
            EffectsClip.GRAIN_STRENGTH, EffectsClip.VHS_STRENGTH, EffectsClip.VINTAGE_STRENGTH,
            EffectsClip.VINTAGE_DUST, EffectsClip.BLUR_RADIAL, EffectsClip.RAIN_STRENGTH,
            EffectsClip.HEAT_STRENGTH, EffectsClip.LIGHT_LEAK_STRENGTH))
        {
            active |= values != null && Math.abs(values.getOrDefault(id, 0D)) > 0.000001D;
        }
        for (String id : List.of(EffectsClip.GRADE_LIFT, EffectsClip.GRADE_GAMMA, EffectsClip.GRADE_GAIN))
        {
            active |= colorValues != null && (colorValues.getOrDefault(id, 0) & 0xFFFFFF) != 0;
        }
        if (!active)
        {
            return false;
        }

        this.init();

        if (this.failed || this.program == 0)
        {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        RenderTarget fb = mc.gameRenderer.mainRenderTarget();
        int fbW = fb.width;
        int fbH = fb.height;

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);

        if (this.tempTex == null)
        {
            this.tempTex = new Texture();
            this.tempTex.setFormat(TextureFormat.RGBA_U8);
            this.tempTex.setFilter(GL11.GL_LINEAR);
            this.tempTex.setWrap(GL12.GL_CLAMP_TO_EDGE);
        }

        int target = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target);
        this.tempTex.bind();

        if (this.tempTex.width != fbW || this.tempTex.height != fbH)
        {
            this.tempTex.setSize(fbW, fbH);
        }

        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, fbW, fbH);
        this.tempTex.unbind();
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target);

        GlStateManager._glUseProgram(this.program);

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        this.tempTex.bind();
        GL20.glUniform1i(this.uSampler, 0);

        float time = values.getOrDefault("effects.time", 0D).floatValue();
        GL20.glUniform1f(this.uTime, time);

        /* Vignette */
        float vigStr = values != null && values.containsKey(EffectsClip.VIGNETTE_STRENGTH) ? values.get(EffectsClip.VIGNETTE_STRENGTH).floatValue() : 0F;
        float vigSmooth = values != null && values.containsKey(EffectsClip.VIGNETTE_SMOOTHNESS) ? values.get(EffectsClip.VIGNETTE_SMOOTHNESS).floatValue() : 0.5F;
        int vigColor = colorValues != null && colorValues.containsKey(EffectsClip.VIGNETTE_COLOR) ? colorValues.get(EffectsClip.VIGNETTE_COLOR) : 0xFF000000;
        GL20.glUniform1f(this.uVigStr, vigStr);
        GL20.glUniform1f(this.uVigSmooth, vigSmooth);
        GL20.glUniform3f(this.uVigColor, ((vigColor >> 16) & 0xFF) / 255F, ((vigColor >> 8) & 0xFF) / 255F, (vigColor & 0xFF) / 255F);

        /* Color Grade */
        GL20.glUniform1f(this.uBrightness, values != null && values.containsKey(EffectsClip.GRADE_BRIGHTNESS) ? values.get(EffectsClip.GRADE_BRIGHTNESS).floatValue() : 0F);
        GL20.glUniform1f(this.uContrast, values != null && values.containsKey(EffectsClip.GRADE_CONTRAST) ? values.get(EffectsClip.GRADE_CONTRAST).floatValue() : 0F);
        GL20.glUniform1f(this.uSaturation, values != null && values.containsKey(EffectsClip.GRADE_SATURATION) ? values.get(EffectsClip.GRADE_SATURATION).floatValue() : 0F);
        GL20.glUniform1f(this.uHue, values != null && values.containsKey(EffectsClip.GRADE_HUE) ? values.get(EffectsClip.GRADE_HUE).floatValue() : 0F);

        this.uploadColorUniform(this.uLift, colorValues, EffectsClip.GRADE_LIFT);
        this.uploadColorUniform(this.uGamma, colorValues, EffectsClip.GRADE_GAMMA);
        this.uploadColorUniform(this.uGain, colorValues, EffectsClip.GRADE_GAIN);

        /* Film Grain */
        float grainStr = values != null && values.containsKey(EffectsClip.GRAIN_STRENGTH) ? values.get(EffectsClip.GRAIN_STRENGTH).floatValue() : 0F;
        float grainSize = values != null && values.containsKey(EffectsClip.GRAIN_SIZE) ? values.get(EffectsClip.GRAIN_SIZE).floatValue() : 1F;
        GL20.glUniform1f(this.uGrainStr, grainStr);
        GL20.glUniform1f(this.uGrainSize, Math.max(1F, grainSize));
        GL20.glUniform1f(this.uGrainSeed, (float) ((Math.sin(time * 123.45D + values.getOrDefault("effects.seed", 0D) * 17.31D) * 43758.5453D) % 1D));

        /* Aberration */
        GL20.glUniform1f(this.uAberration, values != null && values.containsKey(EffectsClip.ABERRATION_STRENGTH) ? values.get(EffectsClip.ABERRATION_STRENGTH).floatValue() : 0F);
        GL20.glUniform1f(this.uAberrationAngle, values != null && values.containsKey(EffectsClip.ABERRATION_ANGLE) ? values.get(EffectsClip.ABERRATION_ANGLE).floatValue() : 0F);
        GL20.glUniform1f(this.uAberrationDirectional, values != null && values.containsKey(EffectsClip.ABERRATION_DIRECTIONAL) ? values.get(EffectsClip.ABERRATION_DIRECTIONAL).floatValue() : 0F);
        GL20.glUniform1f(this.uAberrationRadius, values != null && values.containsKey(EffectsClip.ABERRATION_RADIUS) ? values.get(EffectsClip.ABERRATION_RADIUS).floatValue() : 1F);
        GL20.glUniform1f(this.uAberrationHardness, values != null && values.containsKey(EffectsClip.ABERRATION_HARDNESS) ? values.get(EffectsClip.ABERRATION_HARDNESS).floatValue() : 1F);
        GL20.glUniform1f(this.uAberrationBalance, values != null && values.containsKey(EffectsClip.ABERRATION_BALANCE) ? values.get(EffectsClip.ABERRATION_BALANCE).floatValue() : 0F);
        GL20.glUniform2f(this.uAberrationCenter, 0.5F, 0.5F);
        GL20.glUniform1f(this.uAberrationGreen, values != null && values.containsKey(EffectsClip.ABERRATION_GREEN) ? values.get(EffectsClip.ABERRATION_GREEN).floatValue() : 0F);
        GL20.glUniform1f(this.uAberrationSpectrum, values != null && values.containsKey(EffectsClip.ABERRATION_SPECTRUM) ? values.get(EffectsClip.ABERRATION_SPECTRUM).floatValue() : 0F);

        /* Lens Distortion */
        GL20.glUniform1f(this.uLensDistortion, values != null && values.containsKey(EffectsClip.LENS_DISTORTION) ? values.get(EffectsClip.LENS_DISTORTION).floatValue() : 0F);
        GL20.glUniform1f(this.uLensRadiusX, values != null && values.containsKey(EffectsClip.LENS_RADIUS_X) ? values.get(EffectsClip.LENS_RADIUS_X).floatValue() : 1F);
        GL20.glUniform1f(this.uLensRadiusY, values != null && values.containsKey(EffectsClip.LENS_RADIUS_Y) ? values.get(EffectsClip.LENS_RADIUS_Y).floatValue() : 1F);
        GL20.glUniform1f(this.uLensHardness, values != null && values.containsKey(EffectsClip.LENS_HARDNESS) ? values.get(EffectsClip.LENS_HARDNESS).floatValue() : 1F);
        GL20.glUniform1f(this.uLensSharpen, values != null && values.containsKey(EffectsClip.LENS_SHARPEN) ? values.get(EffectsClip.LENS_SHARPEN).floatValue() : 0F);

        /* VHS, Vintage, Blur, Rain, Dust, Heat, Light Leak */
        GL20.glUniform1f(this.uVHS, values != null && values.containsKey(EffectsClip.VHS_STRENGTH) ? values.get(EffectsClip.VHS_STRENGTH).floatValue() : 0F);
        GL20.glUniform1f(this.uVintage, values != null && values.containsKey(EffectsClip.VINTAGE_STRENGTH) ? values.get(EffectsClip.VINTAGE_STRENGTH).floatValue() : 0F);
        GL20.glUniform1f(this.uRadialBlur, values != null && values.containsKey(EffectsClip.BLUR_RADIAL) ? values.get(EffectsClip.BLUR_RADIAL).floatValue() : 0F);
        GL20.glUniform1f(this.uRain, values != null && values.containsKey(EffectsClip.RAIN_STRENGTH) ? values.get(EffectsClip.RAIN_STRENGTH).floatValue() : 0F);
        GL20.glUniform1f(this.uDust, values != null && values.containsKey(EffectsClip.VINTAGE_DUST) ? values.get(EffectsClip.VINTAGE_DUST).floatValue() : 0F);
        GL20.glUniform1f(this.uLightLeak, values != null && values.containsKey(EffectsClip.LIGHT_LEAK_STRENGTH) ? values.get(EffectsClip.LIGHT_LEAK_STRENGTH).floatValue() : 0F);
        GL20.glUniform1f(this.uHeatStrength, values != null && values.containsKey(EffectsClip.HEAT_STRENGTH) ? values.get(EffectsClip.HEAT_STRENGTH).floatValue() : 0F);
        GL20.glUniform1f(this.uHeatSpeed, values != null && values.containsKey(EffectsClip.HEAT_SPEED) ? values.get(EffectsClip.HEAT_SPEED).floatValue() : 1F);
        GL20.glUniform1f(this.uHeatScale, values != null && values.containsKey(EffectsClip.HEAT_SCALE) ? values.get(EffectsClip.HEAT_SCALE).floatValue() : 10F);

        GlStateManager._disableDepthTest();
        GlStateManager._disableCull();
        GlStateManager._disableBlend(0);

        /* Native GUI samplers can require mipmaps that this scene copy does not have. */
        int sampler = GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING, 0);
        GL33.glBindSampler(0, 0);
        try
        {
            GL30.glBindVertexArray(this.vao);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
            GL30.glBindVertexArray(0);
        }
        finally
        {
            GL33.glBindSampler(0, sampler);
        }

        GlStateManager._glUseProgram(0);
        this.tempTex.unbind();

        GlStateManager._enableBlend(0);

        return true;
    }

    private void uploadColorUniform(int location, Map<String, Integer> colorValues, String key)
    {
        if (location == -1)
        {
            return;
        }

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

    private String source(String name)
    {
        try (InputStream stream = EffectsShader.class.getResourceAsStream("/assets/bbs/shaders/core/" + name))
        {
            if (stream == null)
            {
                throw new IOException(name);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        catch (IOException exception)
        {
            LoggerFactory.getLogger(EffectsShader.class).error("Unable to load scene effect shader", exception);
            return "";
        }
    }

    public void delete()
    {
        if (this.tempTex != null)
        {
            this.tempTex.delete();
            this.tempTex = null;
        }
        if (this.program != 0)
        {
            GL20.glDeleteProgram(this.program);
        }
        if (this.vao != 0)
        {
            GL30.glDeleteVertexArrays(this.vao);
        }
        if (this.vbo != 0)
        {
            GL15.glDeleteBuffers(this.vbo);
        }
        this.program = this.vao = this.vbo = 0;
        this.initialized = this.failed = false;
    }
}
