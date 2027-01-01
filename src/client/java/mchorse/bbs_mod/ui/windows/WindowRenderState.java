package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.platform.Programs;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * Restores Minecraft's cached rendering state as well as framebuffer/viewport state.
 */
final class WindowRenderState implements AutoCloseable
{
    private final int drawFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
    private final int readFramebuffer = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
    private final int[] viewport = new int[4];
    private final int[] scissor = new int[4];
    private final float[] clearColor = new float[4];
    private final RenderBackend.ProjectionState projection = new RenderBackend.ProjectionState();
    private final GpuProgram shader = Programs.current();
    private final float[] shaderColor = RenderSystem.getShaderColor().clone();
    private final int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    private final RenderBackend.ProgramState programState = new RenderBackend.ProgramState();
    private final int vertexArray = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
    private final int arrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
    private final int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
    private final int binding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    private final int texture0;
    private final boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
    private final boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
    private final boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
    private final boolean scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
    private final boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
    private final int depthFunction = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
    private final int blendSource = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
    private final int blendDestination = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
    private final int blendSourceAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
    private final int blendDestinationAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
    private final int[] textures = new int[12];

    private static int existingTexture(int texture)
    {
        /* Window destruction may delete an attachment that was bound on entry. */
        return texture == 0 || GL11.glIsTexture(texture) ? texture : 0;
    }

    WindowRenderState()
    {
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, this.viewport);
        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, this.scissor);
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, this.clearColor);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        this.texture0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        RenderSystem.activeTexture(this.activeTexture);

        for (int i = 0; i < this.textures.length; i++)
        {
            this.textures[i] = RenderSystem.getShaderTexture(i);
        }

        RenderBackend.pushModelView();
    }

    @Override
    public void close()
    {
        RenderBackend.popModelView();
        RenderBackend.applyModelView();
        this.projection.close();
        RenderBackend.bindShader(this.shader);
        RenderSystem.setShaderColor(this.shaderColor[0], this.shaderColor[1], this.shaderColor[2], this.shaderColor[3]);

        for (int i = 0; i < this.textures.length; i++)
        {
            RenderSystem.setShaderTexture(i, this.textures[i]);
        }

        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        RenderSystem.bindTexture(existingTexture(this.texture0));
        RenderSystem.activeTexture(this.activeTexture);
        RenderSystem.bindTexture(existingTexture(this.binding));
        GlStateManager._glUseProgram(this.program);
        this.programState.close();
        GL30.glBindVertexArray(this.vertexArray);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.arrayBuffer);
        /* Raw VAO restoration invalidates Minecraft's cached vertex-buffer binding. */
        BufferUploader.invalidate();
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.drawFramebuffer);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.readFramebuffer);
        RenderSystem.viewport(this.viewport[0], this.viewport[1], this.viewport[2], this.viewport[3]);
        RenderSystem.clearColor(this.clearColor[0], this.clearColor[1], this.clearColor[2], this.clearColor[3]);
        RenderSystem.depthMask(this.depthMask);
        RenderSystem.depthFunc(this.depthFunction);
        RenderSystem.blendFuncSeparate(this.blendSource, this.blendDestination,
            this.blendSourceAlpha, this.blendDestinationAlpha);

        if (this.depth)
        {
            RenderSystem.enableDepthTest();
        }
        else
        {
            RenderSystem.disableDepthTest();
        }

        if (this.cull)
        {
            RenderSystem.enableCull();
        }
        else
        {
            RenderSystem.disableCull();
        }

        if (this.blend)
        {
            RenderSystem.enableBlend();
        }
        else
        {
            RenderSystem.disableBlend();
        }

        if (this.scissorEnabled)
        {
            RenderSystem.enableScissor(this.scissor[0], this.scissor[1], this.scissor[2], this.scissor[3]);
        }
        else
        {
            RenderSystem.disableScissor();
        }
    }
}
