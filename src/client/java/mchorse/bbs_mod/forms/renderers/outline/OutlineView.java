package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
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
    /** Whether an outline of this frame goes around the cubes, and how many marks its models have taken. */
    private boolean cubes;
    private int cubeMarks;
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

    /** An outline of this frame goes around the cubes: what is captured from now on has the marks of its cubes. */
    void useCubes()
    {
        this.cubes = true;
    }

    /** @return the number the marks of a model that has {@code count} of them begin after */
    int reserveCubes(int count)
    {
        int base = this.cubeMarks;

        this.cubeMarks += count;

        return base;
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
        this.cubes = false;
        this.cubeMarks = 0;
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

                this.targets.useCubes(this.cubes);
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
            /* An outline around the cubes that captured nothing asked for them after the last capture */
            this.targets.useCubes(this.cubes);
            this.targets.copySceneDepth(state.draw, state.viewport[0], state.viewport[1]);
            GlStateManager._disableScissorTest();
            GlStateManager._disableDepthTest();
            GlStateManager._depthMask(false);
            GlStateManager._disableBlend();
            GlStateManager._disableCull();
            GlStateManager._colorMask(true, true, true, true);
            GL11.glDisable(GL11.GL_STENCIL_TEST);

            /* The film preview of a shader pack shows the target squeezed on one axis, and the outline is longer there by what the squeeze takes */
            float[] stretch = BBSRendering.getPreviewStretch(this.targets.width, this.targets.height);

            this.buildTiles(stretch);
            this.targets.horizontal.apply();

            ShaderProgram horizontal = BBSShaders.getOutlineHorizontal();
            /* Without marks nothing reads them: any texture fills the slot */
            int cubes = this.cubes ? this.targets.cubes.id : this.targets.mask.textures.get(0).id;

            ShaderDrawScope.setShaderTexture(0, this.targets.mask.textures.get(1).id);
            ShaderDrawScope.setShaderTexture(1, this.targets.mask.textures.get(2).id);
            ShaderDrawScope.setShaderTexture(2, this.targets.sceneDepth.id);
            ShaderDrawScope.setShaderTexture(3, this.targets.tilesNear.getMainTexture().id);
            ShaderDrawScope.setShaderTexture(4, cubes);
            BBSShaders.uniformInt(horizontal, "Cubes", this.cubes ? 1 : 0);
            BBSShaders.uniformInt(horizontal, "Radius", (int) Math.ceil(this.radius));
            BBSShaders.uniformInt(horizontal, "SceneSampleRadius", this.sceneSampleRadius);
            BBSShaders.uniform(horizontal, "Stretch", stretch[0], stretch[1]);
            FullscreenPass.draw(BBSShaders.outlineHorizontalPipeline, horizontal);

            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, state.draw);
            state.restoreViewport();
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

            ShaderProgram composite = BBSShaders.getOutlineComposite();
            ShaderDrawScope.setShaderTexture(0, this.targets.mask.textures.get(0).id);
            ShaderDrawScope.setShaderTexture(1, this.targets.mask.textures.get(1).id);
            ShaderDrawScope.setShaderTexture(2, this.targets.mask.textures.get(2).id);
            ShaderDrawScope.setShaderTexture(3, this.targets.sceneDepth.id);
            ShaderDrawScope.setShaderTexture(4, this.targets.horizontal.getMainTexture().id);
            ShaderDrawScope.setShaderTexture(5, this.targets.tilesNear.getMainTexture().id);
            /* Without a gradient nothing reads the table: any texture fills the slot */
            ShaderDrawScope.setShaderTexture(6, this.gradients.isEmpty() ? this.targets.mask.textures.get(0).id : this.gradients.upload());
            ShaderDrawScope.setShaderTexture(7, cubes);
            BBSShaders.uniformInt(composite, "Cubes", this.cubes ? 1 : 0);
            BBSShaders.uniformInt(composite, "Radius", (int) Math.ceil(this.radius));
            BBSShaders.uniform(composite, "Stretch", stretch[0], stretch[1]);
            BBSShaders.uniform(composite, "Seconds", Float.isNaN(this.rainbowSeconds) ? seconds : this.rainbowSeconds);
            FullscreenPass.draw(BBSShaders.outlineCompositePipeline, composite);
        }
    }

    /**
     * Maps where the mask holds something and how wide its outlines are: one pixel per tile, then dilated by a tile so that
     * one fetch tells whether an outline (whose radius never exceeds the tiles of its reach) can reach a pixel, and how far.
     * The passes that follow skip every other pixel and search no farther than that.
     */
    private void buildTiles(float[] stretch)
    {
        ShaderProgram tiles = BBSShaders.getOutlineTiles();
        int radius = (int) Math.ceil(this.radius);
        int reachX = (int) Math.ceil((radius + 0.5F) * stretch[0]) - 1;
        int reachY = (int) Math.ceil((radius + 0.5F) * stretch[1]) - 1;

        this.targets.tiles.apply();
        ShaderDrawScope.setShaderTexture(0, this.targets.mask.textures.get(1).id);
        BBSShaders.uniformInt(tiles, "Pass", 0);
        BBSShaders.uniformInt(tiles, "TileReach", Math.max(1, (reachX + OutlineTargets.TILE - 1) / OutlineTargets.TILE),
            Math.max(1, (reachY + OutlineTargets.TILE - 1) / OutlineTargets.TILE));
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
