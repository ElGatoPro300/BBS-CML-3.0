package mchorse.bbs_mod.graphics.texture;

import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

/** Preserves texture bindings and pixel unpack state around render-thread uploads. */
public final class TextureUploadState implements AutoCloseable
{
    private final int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
    private final int binding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
    private final int rowLength = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
    private final int skipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
    private final int skipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
    private final int alignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);

    @Override
    public void close()
    {
        /* Raw GL restores leave Minecraft's binding cache pointing at the upload. */
        GlStateManager._activeTexture(this.activeTexture);
        GlStateManager._bindTexture(this.binding == 0 || GL11.glIsTexture(this.binding) ? this.binding : 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, this.rowLength);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, this.skipPixels);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, this.skipRows);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, this.alignment);
    }
}
