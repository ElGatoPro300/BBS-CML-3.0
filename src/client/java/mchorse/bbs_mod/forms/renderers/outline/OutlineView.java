package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import com.mojang.blaze3d.systems.RenderSystem;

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

    private static void drawQuad(ShaderProgram shader)
    {
        RenderSystem.setShader(() -> shader);
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE);
        builder.vertex(-1F, -1F, 0F).texture(0F, 0F).next();
        builder.vertex(1F, -1F, 0F).texture(1F, 0F).next();
        builder.vertex(1F, 1F, 0F).texture(1F, 1F).next();
        builder.vertex(-1F, -1F, 0F).texture(0F, 0F).next();
        builder.vertex(1F, 1F, 0F).texture(1F, 1F).next();
        builder.vertex(-1F, 1F, 0F).texture(0F, 1F).next();
        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    int addGroup(float thickness)
    {
        this.radius = Math.max(this.radius, thickness);

        return ++this.groups;
    }

    void reset()
    {
        this.populated = false;
        this.groups = 0;
        this.radius = 0F;
    }

    void capture(Runnable geometry)
    {
        BBSRendering.renderOffscreen(() ->
        {
            try (OutlineRenderState state = new OutlineRenderState())
            {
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
                RenderSystem.activeTexture(GL13.GL_TEXTURE0);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, RenderSystem.getShaderTexture(0));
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
        try (OutlineRenderState state = new OutlineRenderState())
        {
            this.targets.copySceneDepth(state.draw, state.viewport[0], state.viewport[1]);
            RenderSystem.disableScissor();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.colorMask(true, true, true, true);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            this.targets.horizontal.apply();

            ShaderProgram horizontal = BBSShaders.getOutlineHorizontal();
            RenderSystem.setShaderTexture(0, this.targets.mask.textures.get(1).id);
            RenderSystem.setShaderTexture(1, this.targets.mask.textures.get(2).id);
            RenderSystem.setShaderTexture(2, this.targets.sceneDepth.id);
            horizontal.getUniform("Radius").set((int) Math.ceil(this.radius));
            drawQuad(horizontal);

            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, state.draw);
            state.restoreViewport();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            ShaderProgram composite = BBSShaders.getOutlineComposite();
            RenderSystem.setShaderTexture(0, this.targets.mask.textures.get(0).id);
            RenderSystem.setShaderTexture(1, this.targets.mask.textures.get(1).id);
            RenderSystem.setShaderTexture(2, this.targets.mask.textures.get(2).id);
            RenderSystem.setShaderTexture(3, this.targets.sceneDepth.id);
            RenderSystem.setShaderTexture(4, this.targets.horizontal.getMainTexture().id);
            composite.getUniform("Radius").set((int) Math.ceil(this.radius));
            composite.getUniform("Seconds").set(seconds);
            drawQuad(composite);
        }
    }


    @Override
    public void close()
    {
        this.targets.close();
    }
}
