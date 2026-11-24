package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.outline.OutlineScreenGradient;

import net.minecraft.client.gl.ShaderProgram;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

/** A frame's mask, visibility filter and final composition, independent of model traversal. */
final class OutlineView implements AutoCloseable
{
    private final OutlineTargets targets = new OutlineTargets();
    private boolean populated;
    private int groups;
    private float radius;
    private int sceneSampleRadius;
    /** The clock of the rainbow of the styles of this frame, in seconds, or NaN when no style has one. */
    private float rainbowSeconds = Float.NaN;
    private boolean rainbowDeterministic;
    /** The custom gradient of each style id of this frame (the row {@code id - 1}), read by the composition from the style it selects. */
    private final OutlineGradientRows gradients = new OutlineGradientRows();

    int addGroup(float thickness, boolean jitteredScene)
    {
        return this.addGroup(thickness, jitteredScene, null);
    }

    /** @param gradient the custom gradient of the style of the group, or {@code null} when it has none */
    int addGroup(float thickness, boolean jitteredScene, OutlineScreenGradient gradient)
    {
        this.radius = Math.max(this.radius, thickness);
        this.sceneSampleRadius = jitteredScene ? 1 : this.sceneSampleRadius;
        this.groups += 1;
        this.gradients.set(this.groups, gradient);

        return this.groups;
    }

    /** Gives the gradient of a style id the frame of its form (see {@link OutlineGradientRows}); a style with no gradient ignores it. */
    void gradientFrame(int id, float[] corners)
    {
        this.gradients.setFrame(id, corners);
    }

    /** Gives a style id the frame another one has (the shells of a render layer are outlined apart but colored by the same form). */
    void copyGradientFrame(int from, int to)
    {
        this.gradients.setFrame(to, this.gradients.frameOf(from));
    }

    /** The rainbow moves with the clock of the modifier that has it; the last style that has one sets it for the view. */
    void useRainbowTime(float seconds, boolean deterministic)
    {
        /* A style on the clock of the frame wins over one on the wall clock: the view has one clock */
        if (this.rainbowDeterministic && !deterministic)
        {
            return;
        }

        this.rainbowSeconds = seconds;
        this.rainbowDeterministic = deterministic;
    }

    void reset()
    {
        this.rainbowSeconds = Float.NaN;
        this.rainbowDeterministic = false;
        this.populated = false;
        this.gradients.clear();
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
            GlStateManager._disableBlend();
            GlStateManager._disableCull();
            GlStateManager._colorMask(true, true, true, true);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            this.buildTiles();
            this.targets.horizontal.apply();

            ShaderProgram horizontal = BBSShaders.getOutlineHorizontal();
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(this.targets.mask.textures.get(1).id);
            GlStateManager._activeTexture(GL13.GL_TEXTURE1);
            GlStateManager._bindTexture(this.targets.mask.textures.get(2).id);
            GlStateManager._activeTexture(GL13.GL_TEXTURE2);
            GlStateManager._bindTexture(this.targets.sceneDepth.id);
            GlStateManager._activeTexture(GL13.GL_TEXTURE3);
            GlStateManager._bindTexture(this.targets.tilesNear.getMainTexture().id);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            BBSShaders.uniformInt(horizontal, "SceneSampleRadius", this.sceneSampleRadius);
            BBSShaders.uniformInt(horizontal, "Radius", (int) Math.ceil(this.radius));
            FullscreenPass.draw(BBSShaders.getOutlineHorizontalLayer());

            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, state.draw);
            state.restoreViewport();
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

            ShaderProgram composite = BBSShaders.getOutlineComposite();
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
            GlStateManager._activeTexture(GL13.GL_TEXTURE5);
            GlStateManager._bindTexture(this.targets.tilesNear.getMainTexture().id);
            GlStateManager._activeTexture(GL13.GL_TEXTURE6);
            GlStateManager._bindTexture(this.gradients.isEmpty() ? this.targets.mask.textures.get(0).id : this.gradients.upload());
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            BBSShaders.uniformInt(composite, "SceneSampleRadius", this.sceneSampleRadius);
            BBSShaders.uniformInt(composite, "Radius", (int) Math.ceil(this.radius));
            BBSShaders.uniform(composite, "Seconds", Float.isNaN(this.rainbowSeconds) ? seconds : this.rainbowSeconds);
            FullscreenPass.draw(BBSShaders.getOutlineCompositeLayer());
        }
    }

    /**
     * Maps where the mask holds something and how wide its outlines are: one pixel per tile, then dilated by a tile so that
     * one fetch tells whether an outline (whose radius never exceeds a tile) can reach a pixel, and how far. The passes that
     * follow skip every other pixel and search no farther than that.
     */
    private void buildTiles()
    {
        ShaderProgram tiles = BBSShaders.getOutlineTiles();

        this.targets.tiles.apply();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(this.targets.mask.textures.get(1).id);
        BBSShaders.uniformInt(tiles, "Pass", 0);
        FullscreenPass.draw(BBSShaders.outlineTilesPipeline, tiles);

        this.targets.tilesNear.apply();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(this.targets.tiles.getMainTexture().id);
        BBSShaders.uniformInt(tiles, "Pass", 1);
        FullscreenPass.draw(BBSShaders.outlineTilesPipeline, tiles);
    }

    @Override
    public void close()
    {
        this.targets.close();
        this.gradients.close();
    }
}
