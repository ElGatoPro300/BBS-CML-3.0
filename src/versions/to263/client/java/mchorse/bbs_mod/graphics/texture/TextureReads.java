package mchorse.bbs_mod.graphics.texture;

import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/** What a texture of the graphics card has. */
public final class TextureReads
{
    private TextureReads()
    {}

    /** How many pixels a side of a texture can have. */
    public static int maxSize()
    {
        return GL11.glGetInteger(GL11.GL_MAX_TEXTURE_SIZE);
    }

    /** @return its width and its height, or {@code null} when it has no picture */
    public static int[] size(int id)
    {
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);

        int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);

        return width <= 0 || height <= 0 ? null : new int[] {width, height};
    }

    /** @return its picture, four bytes for each pixel, to free with {@link MemoryUtil}; {@code null} when it has none */
    public static ByteBuffer pixels(int id)
    {
        int[] size = size(id);

        if (size == null)
        {
            return null;
        }

        ByteBuffer buffer = MemoryUtil.memAlloc(size[0] * size[1] * 4);

        try (TextureUploadState state = new TextureUploadState())
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
        }

        return buffer;
    }
}
