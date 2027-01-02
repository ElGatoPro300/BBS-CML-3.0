package mchorse.bbs_mod.graphics.texture;

import com.mojang.blaze3d.textures.GpuTexture;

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
        return 8192;
    }

    /** @return its width and its height, or {@code null} when it has no picture */
    public static int[] size(int id)
    {
        Texture own = GpuTextureRegistry.get(id);

        if (own != null)
        {
            return own.width > 0 && own.height > 0 ? new int[] {own.width, own.height} : null;
        }

        GpuTexture texture = GpuTextureRegistry.resolveTexture(id);

        return texture == null || texture.isClosed() ? null : new int[] {texture.getWidth(0), texture.getHeight(0)};
    }

    /** @return its picture, four bytes for each pixel, to free with {@link MemoryUtil}; {@code null} when it has none */
    public static ByteBuffer pixels(int id)
    {
        GpuTexture texture = GpuTextureRegistry.resolveTexture(id);
        ByteBuffer bytes = texture == null || texture.isClosed() ? null : Texture.bytesFromGpuTexture(texture);

        if (bytes == null || texture.getFormat().blockSize() == 4)
        {
            return bytes;
        }

        /* The letters of a font only have how much there is of them */
        int size = texture.getFormat().blockSize();
        int count = texture.getWidth(0) * texture.getHeight(0);
        ByteBuffer pixels = MemoryUtil.memAlloc(count * 4);

        for (int i = 0; i < count; i++)
        {
            byte value = bytes.get(i * size + size - 1);

            for (int part = 0; part < 4; part++)
            {
                pixels.put(i * 4 + part, value);
            }
        }

        MemoryUtil.memFree(bytes);

        return pixels;
    }
}
