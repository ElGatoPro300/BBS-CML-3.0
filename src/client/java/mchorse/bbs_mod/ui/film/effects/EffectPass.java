package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.graphics.texture.Texture;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.HashMap;
import java.util.Map;

/** A shader over the whole picture, which is made the first time that it is used. */
final class EffectPass
{
    private final String shader;
    private final Map<String, Integer> uniforms = new HashMap<>();

    private boolean initialized;
    private int program;
    private int vao;
    private int vbo;

    /** @param shader the name of the fragment shader */
    EffectPass(String shader)
    {
        this.shader = shader;
    }

    /** @return whether it can be used: {@link #end()} has to be called then */
    boolean begin()
    {
        if (!this.initialized)
        {
            this.initialized = true;
            this.program = PostProcessShaderHelper.compileProgram("scene_effects.vsh", this.shader);

            if (this.program != 0)
            {
                int[] quad = PostProcessShaderHelper.createFullscreenQuad();

                this.vao = quad[0];
                this.vbo = quad[1];
            }
        }

        if (this.program == 0)
        {
            return false;
        }

        GlStateManager._glUseProgram(this.program);

        return true;
    }

    private int getUniform(String name)
    {
        return this.uniforms.computeIfAbsent(name, (key) -> GL20.glGetUniformLocation(this.program, key));
    }

    void set(String name, float x)
    {
        GL20.glUniform1f(this.getUniform(name), x);
    }

    void set(String name, float x, float y)
    {
        GL20.glUniform2f(this.getUniform(name), x, y);
    }

    void set(String name, float x, float y, float z)
    {
        GL20.glUniform3f(this.getUniform(name), x, y, z);
    }

    void set(String name, float x, float y, float z, float w)
    {
        GL20.glUniform4f(this.getUniform(name), x, y, z, w);
    }

    void setInteger(String name, int value)
    {
        GL20.glUniform1i(this.getUniform(name), value);
    }

    void setColor(String name, Map<String, Integer> colors, String id, int fallback)
    {
        PostProcessShaderHelper.uploadColorUniform(this.getUniform(name), colors, id, fallback);
    }

    void setTexture(String name, int unit, int texture)
    {
        RenderSystem.activeTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        this.setInteger(name, unit);
    }

    /** Draws over the framebuffer in use. */
    void draw()
    {
        RenderSystem.disableScissor();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.disableBlend();

        GL30.glBindVertexArray(this.vao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);
    }

    /** @param screen the texture of the first unit */
    void end(Texture screen)
    {
        GlStateManager._glUseProgram(0);
        RenderSystem.activeTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        screen.unbind();
        RenderSystem.enableBlend();
    }

    void delete()
    {
        if (this.program != 0)
        {
            GL20.glDeleteProgram(this.program);
            GL30.glDeleteVertexArrays(this.vao);
            GL15.glDeleteBuffers(this.vbo);
        }

        this.program = this.vao = this.vbo = 0;
        this.uniforms.clear();
        this.initialized = false;
    }
}
