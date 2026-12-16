package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskVolume;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.Pixels;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The image of a Texture mask on the CPU, for the forms that weigh a mask at a point instead of in a shader (a particle form). The
 * weight of a texel is what the shader makes of it: its luminance times its alpha. The image is whatever texture the manager gives for
 * the link <em>now</em>, so an animated texture (.mcmeta) shows the frame the shader would read. Each texture is read back from the GPU
 * once and kept as one byte per texel, for as long as the texture lives.
 */
public final class ColorMaskImage implements ColorMaskVolume.TextureWeight
{
    /** Images larger than this many texels are not read back (a mask is a small shape). */
    private static final long MAX_TEXELS = 4096L * 4096L;

    private static final Map<Texture, ColorMaskImage> CACHE = new WeakHashMap<>();

    private final int width;
    private final int height;
    private final byte[] weights;

    private ColorMaskImage(int width, int height, byte[] weights)
    {
        this.width = width;
        this.height = height;
        this.weights = weights;
    }

    /**
     * Call before the particles of a draw bind their own texture: the first read of a texture binds it for a moment (the binding is put
     * back).
     *
     * @return the image the link shows now, or {@code null} when the link is not set or the texture cannot be read
     */
    public static ColorMaskImage of(Link link)
    {
        if (link == null)
        {
            return null;
        }

        Texture texture = BBSModClient.getTextures().getTexture(link);

        if (texture == null || texture == BBSModClient.getTextures().getError() || !texture.isValid())
        {
            return null;
        }

        ColorMaskImage image = CACHE.get(texture);

        if (image == null)
        {
            image = read(texture);

            if (image != null)
            {
                CACHE.put(texture, image);
            }
        }

        return image;
    }

    private static ColorMaskImage read(Texture texture)
    {
        int width = texture.width;
        int height = texture.height;

        if (width <= 0 || height <= 0 || (long) width * height > MAX_TEXELS)
        {
            return null;
        }

        if (!GlState.isOpenGl())
        {
            Pixels pixels = Texture.pixelsFromTexture(texture);

            if (pixels == null)
            {
                return null;
            }

            try
            {
                ByteBuffer data = pixels.getBuffer();
                byte[] weights = new byte[width * height];

                for (int i = 0; i < weights.length; i++)
                {
                    float red = (data.get(i * 4) & 0xFF) / 255F;
                    float green = (data.get(i * 4 + 1) & 0xFF) / 255F;
                    float blue = (data.get(i * 4 + 2) & 0xFF) / 255F;
                    float alpha = (data.get(i * 4 + 3) & 0xFF) / 255F;

                    weights[i] = (byte) Math.round(Math.min(1F, (red * 0.2126F + green * 0.7152F + blue * 0.0722F) * alpha) * 255F);
                }

                return new ColorMaskImage(width, height, weights);
            }
            finally
            {
                pixels.delete();
            }
        }

        ByteBuffer buffer = MemoryUtil.memAlloc(width * height * 4);
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        try
        {
            GL11.glBindTexture(texture.target, texture.id);
            GL11.glGetTexImage(texture.target, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
            GL11.glBindTexture(texture.target, previous);

            byte[] weights = new byte[width * height];

            for (int i = 0; i < weights.length; i++)
            {
                float red = (buffer.get(i * 4) & 0xFF) / 255F;
                float green = (buffer.get(i * 4 + 1) & 0xFF) / 255F;
                float blue = (buffer.get(i * 4 + 2) & 0xFF) / 255F;
                float alpha = (buffer.get(i * 4 + 3) & 0xFF) / 255F;

                weights[i] = (byte) Math.round(Math.min(1F, (red * 0.2126F + green * 0.7152F + blue * 0.0722F) * alpha) * 255F);
            }

            return new ColorMaskImage(width, height, weights);
        }
        finally
        {
            GL13.glActiveTexture(active);
            MemoryUtil.memFree(buffer);
        }
    }

    /** The texel at {@code u, v} (0 to 1, the top at 0), nearest, clamped to the edge as the sampler of the mask does. */
    @Override
    public float at(double u, double v)
    {
        int x = Math.max(0, Math.min(this.width - 1, (int) Math.floor(u * this.width)));
        int y = Math.max(0, Math.min(this.height - 1, (int) Math.floor(v * this.height)));

        return (this.weights[y * this.width + x] & 0xFF) / 255F;
    }
}
