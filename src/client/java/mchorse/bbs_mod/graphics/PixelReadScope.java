package mchorse.bbs_mod.graphics;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;

/** CPU readback must not inherit the engine's asynchronous pixel buffer or pack layout. */
public final class PixelReadScope implements AutoCloseable
{
    private final int buffer = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
    private final int alignment = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
    private final int rowLength = GL11.glGetInteger(GL11.GL_PACK_ROW_LENGTH);
    private final int skipRows = GL11.glGetInteger(GL11.GL_PACK_SKIP_ROWS);
    private final int skipPixels = GL11.glGetInteger(GL11.GL_PACK_SKIP_PIXELS);

    public PixelReadScope()
    {
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
        GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);
    }

    @Override
    public void close()
    {
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, this.alignment);
        GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, this.rowLength);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, this.skipRows);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, this.skipPixels);
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, this.buffer);
    }
}
