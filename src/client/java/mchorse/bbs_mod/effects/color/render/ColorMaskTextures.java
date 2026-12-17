package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.GlState;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;

/** The unit side of the Texture mask: which texture unit of a program is free for its image. */
public final class ColorMaskTextures
{
    private ColorMaskTextures()
    {}

    /**
     * The first texture unit after the ones the samplers of the program read, so the image never replaces what the
     * program samples (a shader pack uses many).
     */
    public static int freeUnit(int program)
    {
        if (!GlState.isOpenGl())
        {
            return 3;
        }

        int unit = 0;
        int count = GL20.glGetProgrami(program, GL20.GL_ACTIVE_UNIFORMS);

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            IntBuffer size = stack.mallocInt(1);
            IntBuffer type = stack.mallocInt(1);

            for (int i = 0; i < count; i++)
            {
                String name = GL20.glGetActiveUniform(program, i, 256, size, type);

                if (isSampler(type.get(0)))
                {
                    int location = GL20.glGetUniformLocation(program, name);

                    if (location >= 0)
                    {
                        unit = Math.max(unit, GL20.glGetUniformi(program, location) + size.get(0));
                    }
                }
            }
        }

        return Math.min(unit, GL11.glGetInteger(GL20.GL_MAX_TEXTURE_IMAGE_UNITS) - 1);
    }

    private static boolean isSampler(int type)
    {
        return (type >= GL20.GL_SAMPLER_1D && type <= GL20.GL_SAMPLER_2D_SHADOW) || (type >= GL30.GL_SAMPLER_1D_ARRAY && type <= GL30.GL_SAMPLER_CUBE_SHADOW);
    }
}
