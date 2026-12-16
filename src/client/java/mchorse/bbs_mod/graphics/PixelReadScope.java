package mchorse.bbs_mod.graphics;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;

/** CPU readback must not inherit the engine's asynchronous pixel buffer or pack layout on OpenGL; no-op on Vulkan. */
public final class PixelReadScope implements AutoCloseable
{
    private final boolean openGl = GlState.isOpenGl();
    private final int buffer = this.openGl ? GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING) : 0;
    private final int alignment = this.openGl ? GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT) : 4;
    private final int rowLength = this.openGl ? GL11.glGetInteger(GL11.GL_PACK_ROW_LENGTH) : 0;
    private final int skipRows = this.openGl ? GL11.glGetInteger(GL11.GL_PACK_SKIP_ROWS) : 0;
    private final int skipPixels = this.openGl ? GL11.glGetInteger(GL11.GL_PACK_SKIP_PIXELS) : 0;

    public PixelReadScope()
    {
        if (this.openGl)
        {
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);
        }
    }

    @Override
    public void close()
    {
        if (!this.openGl)
        {
            return;
        }

        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, this.alignment);
        GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, this.rowLength);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, this.skipRows);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, this.skipPixels);
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, this.buffer);
    }
}
