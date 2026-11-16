package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.utils.iris.IrisDepthBridge;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.Map;

/**
 * Dedicated post-processing shader pass for anime/manga impact frames.
 */
public class ImpactFrameShader
{
    private boolean initialized;
    private boolean failed;
    private int program;
    private int vao;
    private int vbo;
    private Texture tempTex;
    private Texture depthTex;
    private Texture terrainDepthTex;
    private boolean hasCapturedSceneDepth;
    private boolean hasCapturedTerrainDepth;

    private int uSampler;
    private int uDepthSampler;
    private int uTerrainDepthSampler;
    private int uTexelSize;
    private int uAspect;
    private int uSeed;
    private int uHasDepth;
    private int uDepthFar;
    private int uStrength;
    private int uThreshold;
    private int uContrast;
    private int uEdgeStrength;
    private int uEdgeThickness;
    private int uCenter;
    private int uBlastRadius;
    private int uRaysStrength;
    private int uRaysDensity;
    private int uSmearStrength;
    private int uLightningStrength;
    private int uSlashStrength;
    private int uSlashAngle;
    private int uSlashWidth;
    private int uDepthSplit;
    private int uDepthCutoff;
    private int uCoreGlow;
    private int uInvert;
    private int uDarkColor;
    private int uLightColor;
    private int uCoreColor;

    private void init()
    {
        if (this.initialized || this.failed)
        {
            return;
        }

        this.program = PostProcessShaderHelper.compileProgram("scene_effects.vsh", "impact_frame.fsh");

        if (this.program == 0)
        {
            this.delete();
            this.failed = true;

            return;
        }

        this.uSampler = GL20.glGetUniformLocation(this.program, "u_sampler");
        this.uDepthSampler = GL20.glGetUniformLocation(this.program, "u_depthSampler");
        this.uTerrainDepthSampler = GL20.glGetUniformLocation(this.program, "u_terrainDepthSampler");
        this.uTexelSize = GL20.glGetUniformLocation(this.program, "u_texelSize");
        this.uAspect = GL20.glGetUniformLocation(this.program, "u_aspect");
        this.uSeed = GL20.glGetUniformLocation(this.program, "u_seed");
        this.uHasDepth = GL20.glGetUniformLocation(this.program, "u_hasDepth");
        this.uDepthFar = GL20.glGetUniformLocation(this.program, "u_depthFar");
        this.uStrength = GL20.glGetUniformLocation(this.program, "u_strength");
        this.uThreshold = GL20.glGetUniformLocation(this.program, "u_threshold");
        this.uContrast = GL20.glGetUniformLocation(this.program, "u_contrast");
        this.uEdgeStrength = GL20.glGetUniformLocation(this.program, "u_edgeStrength");
        this.uEdgeThickness = GL20.glGetUniformLocation(this.program, "u_edgeThickness");
        this.uCenter = GL20.glGetUniformLocation(this.program, "u_center");
        this.uBlastRadius = GL20.glGetUniformLocation(this.program, "u_blastRadius");
        this.uRaysStrength = GL20.glGetUniformLocation(this.program, "u_raysStrength");
        this.uRaysDensity = GL20.glGetUniformLocation(this.program, "u_raysDensity");
        this.uSmearStrength = GL20.glGetUniformLocation(this.program, "u_smearStrength");
        this.uLightningStrength = GL20.glGetUniformLocation(this.program, "u_lightningStrength");
        this.uSlashStrength = GL20.glGetUniformLocation(this.program, "u_slashStrength");
        this.uSlashAngle = GL20.glGetUniformLocation(this.program, "u_slashAngle");
        this.uSlashWidth = GL20.glGetUniformLocation(this.program, "u_slashWidth");
        this.uDepthSplit = GL20.glGetUniformLocation(this.program, "u_depthSplit");
        this.uDepthCutoff = GL20.glGetUniformLocation(this.program, "u_depthCutoff");
        this.uCoreGlow = GL20.glGetUniformLocation(this.program, "u_coreGlow");
        this.uInvert = GL20.glGetUniformLocation(this.program, "u_invert");
        this.uDarkColor = GL20.glGetUniformLocation(this.program, "u_darkColor");
        this.uLightColor = GL20.glGetUniformLocation(this.program, "u_lightColor");
        this.uCoreColor = GL20.glGetUniformLocation(this.program, "u_coreColor");

        int[] quadHandles = PostProcessShaderHelper.createFullscreenQuad();

        this.vao = quadHandles[0];
        this.vbo = quadHandles[1];
        this.initialized = true;
    }

    public void captureDepthSnapshot(boolean terrainPass)
    {
        int drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int readFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int activeTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        int[] viewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);

        int w = viewport[2];
        int h = viewport[3];

        if (w <= 0 || h <= 0)
        {
            return;
        }

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        if (terrainPass)
        {
            if (this.terrainDepthTex == null || this.terrainDepthTex.width != w || this.terrainDepthTex.height != h)
            {
                if (this.terrainDepthTex != null)
                {
                    this.terrainDepthTex.delete();
                }

                this.terrainDepthTex = OffscreenTextures.create(w, h, TextureFormat.DEPTH_F24, GL11.GL_NEAREST);
            }

            OffscreenTextures.copyDepth(this.terrainDepthTex, drawFbo, viewport[0], viewport[1]);
            this.hasCapturedTerrainDepth = true;
        }
        else
        {
            if (this.depthTex == null || this.depthTex.width != w || this.depthTex.height != h)
            {
                if (this.depthTex != null)
                {
                    this.depthTex.delete();
                }

                this.depthTex = OffscreenTextures.create(w, h, TextureFormat.DEPTH_F24, GL11.GL_NEAREST);
            }

            OffscreenTextures.copyDepth(this.depthTex, drawFbo, viewport[0], viewport[1]);
            this.hasCapturedSceneDepth = true;
        }

        GlStateManager._bindTexture(prevTex0);
        GlStateManager._activeTexture(activeTex);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
    }

    private int resolveSceneDepthTexture(RenderTarget fb, int fbW, int fbH, boolean needsDepth)
    {
        if (!needsDepth)
        {
            return 0;
        }

        if (this.hasCapturedSceneDepth && this.depthTex != null)
        {
            return this.depthTex.id;
        }

        if (BBSRendering.isIrisShadersEnabled())
        {
            IrisDepthBridge.SceneDepth irisDepth = IrisDepthBridge.sceneDepth();

            if (irisDepth != null && irisDepth.texture() > 0)
            {
                return irisDepth.texture();
            }
        }

        if (fb.getDepthTexture() == null)
        {
            return 0;
        }

        if (this.depthTex == null || this.depthTex.width != fbW || this.depthTex.height != fbH)
        {
            if (this.depthTex != null)
            {
                this.depthTex.delete();
            }

            this.depthTex = OffscreenTextures.create(fbW, fbH, TextureFormat.DEPTH_F24, GL11.GL_NEAREST);
        }

        try (RenderPassState state = new RenderPassState())
        {
            Framebuffer.bindMinecraft(fb);
            int framebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            OffscreenTextures.copyDepth(this.depthTex, framebuffer, 0, 0);
        }

        return this.depthTex.id;
    }

    public boolean apply(Map<String, Double> values, Map<String, Integer> colorValues)
    {
        if (values == null || values.isEmpty())
        {
            this.hasCapturedSceneDepth = false;
            this.hasCapturedTerrainDepth = false;

            return false;
        }

        float strength = values.getOrDefault(EffectsClip.IMPACT_STRENGTH, 0D).floatValue();

        if (strength <= 0.0001F)
        {
            this.hasCapturedSceneDepth = false;
            this.hasCapturedTerrainDepth = false;

            return false;
        }

        this.init();

        if (this.failed || this.program == 0)
        {
            this.hasCapturedSceneDepth = false;
            this.hasCapturedTerrainDepth = false;

            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        RenderTarget fb = mc.gameRenderer.mainRenderTarget();
        int fbW = Math.max(1, fb.width);
        int fbH = Math.max(1, fb.height);

        float edgeStrength = values.getOrDefault(EffectsClip.IMPACT_EDGE_STRENGTH, 0.8D).floatValue();
        float depthSplit = values.getOrDefault(EffectsClip.IMPACT_DEPTH_SPLIT, 0D).floatValue();
        boolean needsDepth = true;

        int depthTexId = this.resolveSceneDepthTexture(fb, fbW, fbH, needsDepth);
        int terrainDepthTexId = (this.hasCapturedTerrainDepth && this.terrainDepthTex != null) ? this.terrainDepthTex.id : depthTexId;
        this.tempTex = PostProcessShaderHelper.captureFramebuffer(fb, this.tempTex);

        GlStateManager._glUseProgram(this.program);

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        this.tempTex.bind();
        GL20.glUniform1i(this.uSampler, 0);

        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._bindTexture(depthTexId > 0 ? depthTexId : this.tempTex.id);
        GL20.glUniform1i(this.uDepthSampler, 1);

        GlStateManager._activeTexture(GL13.GL_TEXTURE2);
        GlStateManager._bindTexture(terrainDepthTexId > 0 ? terrainDepthTexId : this.tempTex.id);
        GL20.glUniform1i(this.uTerrainDepthSampler, 2);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);

        GL20.glUniform2f(this.uTexelSize, 1F / fbW, 1F / fbH);
        GL20.glUniform1f(this.uAspect, (float) fbW / (float) fbH);
        GL20.glUniform1f(this.uHasDepth, depthTexId > 0 ? 1F : 0F);
        GL20.glUniform1f(this.uDepthFar, (float) DepthConvention.FARTHEST);

        float time = values.getOrDefault("effects.time", 0D).floatValue();
        float seedVal = values.getOrDefault("effects.seed", 0D).floatValue();
        GL20.glUniform1f(this.uSeed, seedVal + (float) Math.floor(time * 20F) * 0.173F);

        GL20.glUniform1f(this.uStrength, strength);
        GL20.glUniform1f(this.uThreshold, values.getOrDefault(EffectsClip.IMPACT_THRESHOLD, 0.5D).floatValue());
        GL20.glUniform1f(this.uContrast, values.getOrDefault(EffectsClip.IMPACT_CONTRAST, 0.95D).floatValue());
        GL20.glUniform1f(this.uEdgeStrength, edgeStrength);
        GL20.glUniform1f(this.uEdgeThickness, values.getOrDefault(EffectsClip.IMPACT_EDGE_THICKNESS, 1.5D).floatValue());

        float centerX = values.getOrDefault(EffectsClip.IMPACT_CENTER_X, 0.5D).floatValue();
        float centerY = values.getOrDefault(EffectsClip.IMPACT_CENTER_Y, 0.5D).floatValue();
        GL20.glUniform2f(this.uCenter, centerX, centerY);

        GL20.glUniform1f(this.uBlastRadius, values.getOrDefault(EffectsClip.IMPACT_BLAST_RADIUS, 0.35D).floatValue());
        GL20.glUniform1f(this.uRaysStrength, values.getOrDefault(EffectsClip.IMPACT_RAYS_STRENGTH, 0.8D).floatValue());
        GL20.glUniform1f(this.uRaysDensity, values.getOrDefault(EffectsClip.IMPACT_RAYS_DENSITY, 45D).floatValue());
        GL20.glUniform1f(this.uSmearStrength, values.getOrDefault(EffectsClip.IMPACT_SMEAR_STRENGTH, 0D).floatValue());
        GL20.glUniform1f(this.uLightningStrength, values.getOrDefault(EffectsClip.IMPACT_LIGHTNING_STRENGTH, 0D).floatValue());
        GL20.glUniform1f(this.uSlashStrength, values.getOrDefault(EffectsClip.IMPACT_SLASH_STRENGTH, 0D).floatValue());
        GL20.glUniform1f(this.uSlashAngle, values.getOrDefault(EffectsClip.IMPACT_SLASH_ANGLE, -15D).floatValue());
        GL20.glUniform1f(this.uSlashWidth, values.getOrDefault(EffectsClip.IMPACT_SLASH_WIDTH, 0.08D).floatValue());
        GL20.glUniform1f(this.uDepthSplit, depthSplit);
        GL20.glUniform1f(this.uDepthCutoff, values.getOrDefault(EffectsClip.IMPACT_DEPTH_CUTOFF, 0.2D).floatValue());
        GL20.glUniform1f(this.uCoreGlow, values.getOrDefault(EffectsClip.IMPACT_CORE_GLOW, 0D).floatValue());
        GL20.glUniform1f(this.uInvert, values.getOrDefault(EffectsClip.IMPACT_INVERT, 0D).floatValue());

        PostProcessShaderHelper.uploadColorUniform(this.uDarkColor, colorValues, EffectsClip.IMPACT_DARK_COLOR, 0xFF000000);
        PostProcessShaderHelper.uploadColorUniform(this.uLightColor, colorValues, EffectsClip.IMPACT_LIGHT_COLOR, 0xFFFFFFFF);
        PostProcessShaderHelper.uploadColorUniform(this.uCoreColor, colorValues, EffectsClip.IMPACT_CORE_COLOR, 0xFFFFF4CC);

        PostProcessShaderHelper.drawFullscreenQuad(this.vao, this.tempTex);

        GlStateManager._activeTexture(GL13.GL_TEXTURE2);
        GlStateManager._bindTexture(0);
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._bindTexture(0);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);

        this.hasCapturedSceneDepth = false;
        this.hasCapturedTerrainDepth = false;

        return true;
    }

    public void delete()
    {
        if (this.tempTex != null)
        {
            this.tempTex.delete();
            this.tempTex = null;
        }
        if (this.depthTex != null)
        {
            this.depthTex.delete();
            this.depthTex = null;
        }
        if (this.terrainDepthTex != null)
        {
            this.terrainDepthTex.delete();
            this.terrainDepthTex = null;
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
        this.hasCapturedSceneDepth = this.hasCapturedTerrainDepth = false;
    }
}
