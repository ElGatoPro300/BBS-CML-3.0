package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.RenderPassState;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** A frame's mask, visibility filter and final composition, independent of model traversal. */
final class OutlineView implements AutoCloseable
{
    private final OutlineTargets targets = new OutlineTargets();
    private boolean populated;
    private int groups;
    private float radius;
    private int sceneSampleRadius;

    int addGroup(float thickness, boolean jitteredScene)
    {
        this.radius = Math.max(this.radius, thickness);
        this.sceneSampleRadius = jitteredScene ? 1 : this.sceneSampleRadius;

        return ++this.groups;
    }

    void reset()
    {
        this.populated = false;
        this.groups = 0;
        this.radius = 0F;
        this.sceneSampleRadius = 0;
    }

    void capture(Runnable geometry)
    {
        BBSRendering.renderOffscreen(() ->
        {
            try (RenderPassState state = new RenderPassState())
            {
                GlStateManager._activeTexture(GL13.GL_TEXTURE0);
                int sourceTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

                if (state.viewport[2] <= 0 || state.viewport[3] <= 0)
                {
                    return;
                }

                if (this.targets.width != state.viewport[2] || this.targets.height != state.viewport[3])
                {
                    this.populated = false;
                }

                this.targets.ensure(state.viewport[2], state.viewport[3]);

                if (!this.populated)
                {
                    this.targets.clear();
                    this.populated = true;
                }

                this.targets.mask.bind();
                state.prepareMask(this.targets.width, this.targets.height);
                GlStateManager._activeTexture(GL13.GL_TEXTURE0);
                /* Target allocation binds its own textures; the mask needs the source alpha. */
                GlStateManager._bindTexture(sourceTexture);
                geometry.run();
            }
        });
    }

    void finish(float seconds)
    {
        if (!this.populated)
        {
            this.reset();

            return;
        }

        try
        {
            BBSRendering.renderOffscreen(() -> this.composite(seconds));
        }
        finally
        {
            this.reset();
        }
    }

    private void composite(float seconds)
    {
        try (RenderPassState state = new RenderPassState())
        {
            this.targets.copySceneDepth(state.draw, state.viewport[0], state.viewport[1]);
            GlStateManager._disableScissorTest();
            GlStateManager._disableDepthTest();
            GlStateManager._depthMask(false);
            GlStateManager._disableBlend(0);
            GlStateManager._disableCull();
            BBSRendering.colorMask(true, true, true, true);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            this.targets.horizontal.apply();

            GlProgram horizontal = BBSShaders.getOutlineHorizontal();
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(this.targets.mask.textures.get(1).id);
            GlStateManager._activeTexture(GL13.GL_TEXTURE1);
            GlStateManager._bindTexture(this.targets.mask.textures.get(2).id);
            GlStateManager._activeTexture(GL13.GL_TEXTURE2);
            GlStateManager._bindTexture(this.targets.sceneDepth.id);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            if (horizontal != null && horizontal.getProgramId() > 0)
            {
                BBSShaders.withProgram(horizontal, prog ->
                {
                    int sceneLoc = GL20.glGetUniformLocation(prog.getProgramId(), "SceneSampleRadius");
                    if (sceneLoc != -1)
                    {
                        GL20.glUniform1i(sceneLoc, this.sceneSampleRadius);
                    }
                    int radiusLoc = GL20.glGetUniformLocation(prog.getProgramId(), "Radius");
                    if (radiusLoc != -1)
                    {
                        GL20.glUniform1i(radiusLoc, (int) Math.ceil(this.radius));
                    }
                });
            }
            FullscreenPass.draw(BBSShaders.getOutlineHorizontalLayer());

            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, state.draw);
            state.restoreViewport();
            GlStateManager._enableBlend(0);
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

            GlProgram composite = BBSShaders.getOutlineComposite();
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(this.targets.mask.textures.get(0).id);
            GlStateManager._activeTexture(GL13.GL_TEXTURE1);
            GlStateManager._bindTexture(this.targets.mask.textures.get(1).id);
            GlStateManager._activeTexture(GL13.GL_TEXTURE2);
            GlStateManager._bindTexture(this.targets.mask.textures.get(2).id);
            GlStateManager._activeTexture(GL13.GL_TEXTURE3);
            GlStateManager._bindTexture(this.targets.sceneDepth.id);
            GlStateManager._activeTexture(GL13.GL_TEXTURE4);
            GlStateManager._bindTexture(this.targets.horizontal.getMainTexture().id);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            if (composite != null && composite.getProgramId() > 0)
            {
                BBSShaders.withProgram(composite, prog ->
                {
                    int sceneLoc = GL20.glGetUniformLocation(prog.getProgramId(), "SceneSampleRadius");
                    if (sceneLoc != -1)
                    {
                        GL20.glUniform1i(sceneLoc, this.sceneSampleRadius);
                    }
                    int radiusLoc = GL20.glGetUniformLocation(prog.getProgramId(), "Radius");
                    if (radiusLoc != -1)
                    {
                        GL20.glUniform1i(radiusLoc, (int) Math.ceil(this.radius));
                    }
                    int secondsLoc = GL20.glGetUniformLocation(prog.getProgramId(), "Seconds");
                    if (secondsLoc != -1)
                    {
                        GL20.glUniform1f(secondsLoc, seconds);
                    }
                });
            }
            FullscreenPass.draw(BBSShaders.getOutlineCompositeLayer());
        }
    }


    @Override
    public void close()
    {
        this.targets.close();
    }
}
