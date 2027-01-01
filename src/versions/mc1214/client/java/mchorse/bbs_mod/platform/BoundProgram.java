package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.platform.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/** The program that is bound, to put it back after drawing with others. */
public final class BoundProgram implements AutoCloseable
{
    private final int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

    @Override
    public void close()
    {
        GlStateManager._glUseProgram(this.program);
    }
}
