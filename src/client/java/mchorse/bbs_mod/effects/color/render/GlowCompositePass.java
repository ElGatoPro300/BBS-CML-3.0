package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/** Shared scratch targets filter occluded sources before a separable, half-resolution blur. */
final class GlowCompositePass implements AutoCloseable
{
    /** The radius, in viewport pixels, from which the halo has its full strength. */
    private static final float FADE_RADIUS = 8F;

    private final GlowTargets visible = new GlowTargets(false);
    private final GlowTargets horizontal = new GlowTargets(false);
    private Texture sceneDepth;

    /**
     * The strength of the halo by its radius. A normalised blur of a tiny radius leaves the silhouette at full radiance on top of the
     * form, so the halo grows from nothing over the first pixels instead of appearing at once.
     */
    static float fade(float radius)
    {
        float t = Math.max(0F, Math.min(1F, radius / FADE_RADIUS));

        return t * t * (3F - 2F * t);
    }

    void render(GlowView view, float radius, boolean jittered)
    {
        if (!view.populated)
        {
            return;
        }
        BBSRendering.renderOffscreen(() ->
        {
            try (RenderPassState state = new RenderPassState())
            {
                int width = view.targets.width;
                int height = view.targets.height;
                if (width != state.viewport[2] || height != state.viewport[3])
                {
                    return;
                }
                this.visible.ensure(width, height);
                this.horizontal.ensure(Math.max(1, width / 2), Math.max(1, height / 2));
                if (this.sceneDepth == null || this.sceneDepth.width != width || this.sceneDepth.height != height)
                {
                    if (this.sceneDepth != null)
                    {
                        this.sceneDepth.delete();
                    }
                    this.sceneDepth = OffscreenTextures.create(width, height, TextureFormat.DEPTH_F24, GL11.GL_NEAREST);
                }
                OffscreenTextures.copyDepth(this.sceneDepth, state.draw, state.viewport[0], state.viewport[1]);
                GlStateManager._disableScissorTest();
                GlStateManager._disableDepthTest();
                GlStateManager._depthMask(false);
                GlStateManager._disableBlend(0);
                GlStateManager._disableCull();
                BBSRendering.colorMask(true, true, true, true);
                GL11.glDisable(GL11.GL_STENCIL_TEST);
                this.visible.buffer.apply();
                GlProgram visibility = BBSShaders.getGlowVisibility();
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 0);
                GlStateManager._bindTexture(view.targets.buffer.getMainTexture().id);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 1);
                GlStateManager._bindTexture(view.targets.buffer.textures.get(1).id);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 2);
                GlStateManager._bindTexture(this.sceneDepth.id);
                BBSUniforms.SCREEN_PASS.set("SceneSampleRadius", jittered ? 1 : 0);
                FullscreenPass.draw(BBSShaders.glowVisibilityPipeline, visibility);
                this.horizontal.buffer.apply();
                GlProgram blur = BBSShaders.getGlowBlur();
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 0);
                GlStateManager._bindTexture(this.visible.buffer.getMainTexture().id);
                BBSUniforms.SCREEN_PASS.set("Direction", radius / width, 0F);
                FullscreenPass.draw(BBSShaders.glowBlurPipeline, blur);
                GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, state.draw);
                state.restoreViewport();
                GlStateManager._enableBlend(0);
                GL14.glBlendEquation(GL14.GL_FUNC_ADD);
                GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
                GlProgram composite = BBSShaders.getGlowComposite();
                GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 0);
                GlStateManager._bindTexture(this.horizontal.buffer.getMainTexture().id);
                BBSUniforms.SCREEN_PASS.set("Direction", 0F, radius / height);
                BBSUniforms.SCREEN_PASS.set("Fade", fade(radius));
                FullscreenPass.draw(BBSShaders.glowCompositePipeline, composite);
            }
        });
    }

    @Override
    public void close()
    {
        this.visible.close();
        this.horizontal.close();
        if (this.sceneDepth != null)
        {
            this.sceneDepth.delete();
        }
        this.sceneDepth = null;
    }
}
