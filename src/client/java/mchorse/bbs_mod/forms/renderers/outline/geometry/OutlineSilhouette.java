package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.MultiLink;
import mchorse.bbs_mod.utils.resources.Pixels;

import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The silhouette of a texture as a texture of its own: white everywhere, with the alpha of the original. A program that reads one texture (the
 * vanilla one of a shader pack) discards the texels below an alpha of 0.1, so with this one bound instead of the white one the color of the
 * outline is not drawn where the texture is transparent, without the texture itself showing. A texture with no transparent texel has none: the
 * white one is enough. Made once for each texture (a texture that is loaded again is another one).
 */
final class OutlineSilhouette
{
    /** The alpha below which the program of the pack discards a texel. */
    private static final float THRESHOLD = 0.1F;

    /* Render thread only. The texture of a silhouette (0: the texture has none) by the texture it was made from; a texture that is gone takes its entry along. */
    private static final Map<Texture, Integer> CACHE = new WeakHashMap<>();

    private OutlineSilhouette()
    {}

    /** @return the id of the silhouette of the image, or 0 when it has no transparent texel (or cannot be read) and the white texture does the same */
    static int of(Link image)
    {
        if (image == null || image instanceof MultiLink)
        {
            return 0;
        }

        Texture source = BBSModClient.getTextures().getTexture(image);

        if (source == null)
        {
            return 0;
        }

        Integer cached = CACHE.get(source);

        if (cached == null)
        {
            cached = make(image);
            CACHE.put(source, cached);
        }

        return cached;
    }

    private static int make(Link image)
    {
        Pixels pixels;

        try
        {
            pixels = BBSModClient.getTextures().getPixels(image);
        }
        catch (Exception exception)
        {
            return 0;
        }

        if (pixels == null)
        {
            return 0;
        }

        ByteBuffer data = MemoryUtil.memAlloc(pixels.width * pixels.height * 4);

        try
        {
            boolean transparent = false;

            for (int y = 0; y < pixels.height; y++)
            {
                for (int x = 0; x < pixels.width; x++)
                {
                    float alpha = pixels.getColor(x, y).a;

                    transparent |= alpha < THRESHOLD;
                    data.put((byte) 255).put((byte) 255).put((byte) 255).put((byte) Math.round(Math.max(0F, Math.min(1F, alpha)) * 255F));
                }
            }

            if (!transparent)
            {
                return 0;
            }

            data.flip();

            int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            int id = GL11.glGenTextures();

            GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, pixels.width, pixels.height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, data);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);

            return id;
        }
        finally
        {
            MemoryUtil.memFree(data);
            pixels.delete();
        }
    }
}
