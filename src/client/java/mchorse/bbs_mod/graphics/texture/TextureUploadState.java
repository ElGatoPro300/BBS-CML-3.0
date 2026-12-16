package mchorse.bbs_mod.graphics.texture;

import mchorse.bbs_mod.graphics.GlState;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

/** Preserves OpenGL texture bindings and pixel unpack state around uploads; no-op on non-OpenGL backends. */
public final class TextureUploadState implements AutoCloseable
{
    private final boolean openGl = GlState.isOpenGl();
    private final int activeTexture = this.openGl ? GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) : 0;
    private final int binding = this.openGl ? GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D) : 0;
    private final int rowLength = this.openGl ? GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH) : 0;
    private final int skipPixels = this.openGl ? GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS) : 0;
    private final int skipRows = this.openGl ? GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS) : 0;
    private final int alignment = this.openGl ? GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT) : 4;

    @Override
    public void close()
    {
        if (!this.openGl)
        {
            return;
        }

        /* Raw GL restores leave Minecraft's binding cache pointing at the upload. */
        GlState._activeTexture(this.activeTexture);
        GlState._bindTexture(this.binding == 0 || GL11.glIsTexture(this.binding) ? this.binding : 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, this.rowLength);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, this.skipPixels);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, this.skipRows);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, this.alignment);
    }
}
