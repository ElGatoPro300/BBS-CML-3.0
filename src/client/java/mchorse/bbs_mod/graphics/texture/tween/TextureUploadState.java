package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.graphics.GlState;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

public final class TextureUploadState implements AutoCloseable
{
    private final boolean openGl = GlState.isOpenGl();
    private final int alignment;
    private final int rowLength;
    private final int skipPixels;
    private final int skipRows;

    private TextureUploadState()
    {
        if (this.openGl)
        {
            this.alignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
            this.rowLength = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
            this.skipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
            this.skipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);

            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        }
        else
        {
            this.alignment = 4;
            this.rowLength = 0;
            this.skipPixels = 0;
            this.skipRows = 0;
        }
    }

    public static TextureUploadState push()
    {
        return new TextureUploadState();
    }

    public static void ensureSingleLevelParameters()
    {
        if (GlState.isOpenGl())
        {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        }
    }

    @Override
    public void close()
    {
        if (!this.openGl)
        {
            return;
        }

        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, this.alignment);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, this.rowLength);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, this.skipPixels);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, this.skipRows);
    }
}
