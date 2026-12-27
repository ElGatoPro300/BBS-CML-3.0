package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.MultiLink;
import mchorse.bbs_mod.utils.resources.Pixels;

import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.List;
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

    /* The silhouettes of the textures of the game (an atlas), by the id of the texture and its size: a texture that is read again after a reload has another size or is freed by {@link #release}. */
    private static final Map<List<Integer>, Integer> GAME = new HashMap<>();
    private static final Map<Integer, Texture> GPU_TEXTURES = new HashMap<>();

    private OutlineSilhouette()
    {}

    /**
     * @return the id of the silhouette of a texture of the game (an atlas of the blocks), read back once, or 0 when it has no transparent texel or cannot be read; the sprites of an
     *         atlas that are animated keep the shape of their first frame, as every sprite of the outline
     */
    static int ofGame(int texture)
    {
        if (texture <= 0)
        {
            return 0;
        }

        return ofGameRenderPearl(texture);
    }

    /** Frees the silhouettes of the textures of the game (a resource reload): they are made again when a form asks. */
    static void release()
    {
        for (int id : GAME.values())
        {
            deleteTexture(id);
        }

        GAME.clear();
    }

    static void deleteTexture(int id)
    {
        if (id == 0)
        {
            return;
        }

        Texture gpu = GPU_TEXTURES.remove(id);

        if (gpu != null)
        {
            gpu.delete();

            return;
        }
    }

    private static int ofGameRenderPearl(int texture)
    {
        GpuTexture gpu = GpuTextureRegistry.resolveTexture(texture);

        if (gpu == null || gpu.isClosed())
        {
            return 0;
        }

        int width = gpu.getWidth(0);
        int height = gpu.getHeight(0);
        List<Integer> key = List.of(texture, width, height);
        Integer cached = GAME.get(key);

        if (cached != null)
        {
            return cached;
        }

        Pixels pixels = Texture.pixelsFromGpuTexture(gpu);
        int made = 0;

        if (pixels != null)
        {
            try
            {
                ByteBuffer data = pixels.getBuffer();
                boolean transparent = false;

                for (int i = 0; i < width * height; i++)
                {
                    int alpha = data.get(i * 4 + 3) & 255;

                    transparent |= alpha < THRESHOLD * 255F;
                    data.put(i * 4, (byte) 255).put(i * 4 + 1, (byte) 255).put(i * 4 + 2, (byte) 255);
                }

                data.rewind();
                made = transparent ? upload(data, width, height) : 0;
            }
            finally
            {
                pixels.delete();
            }
        }

        GAME.put(key, made);

        return made;
    }

    static int upload(ByteBuffer data, int width, int height)
    {
        return upload(data, width, height, AddressMode.CLAMP_TO_EDGE);
    }

    private static int upload(ByteBuffer data, int width, int height, AddressMode wrap)
    {
        Texture texture = new Texture();

        texture.setFormat(TextureFormat.RGBA_U8);
        texture.setFilter(FilterMode.NEAREST);
        texture.setWrap(wrap);
        texture.uploadRawBytes(data, width, height);
        GPU_TEXTURES.put(texture.id, texture);

        return texture.id;
    }

    /** @return the id of the silhouette of the image, or 0 when it has no transparent texel (or cannot be read) and the white texture does the same */
    static int of(Link image)
    {
        if (image == null)
        {
            return 0;
        }

        Texture source = BBSModClient.getTextures().getTexture(image);

        if (source == null)
        {
            return 0;
        }

        if (image instanceof MultiLink)
        {
            if (source.id <= 0 || source.width <= 0 || source.height <= 0)
            {
                return 0;
            }

            return ofGame(source.id);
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

            /* It tiles as the image it is made of */
            return upload(data, pixels.width, pixels.height, AddressMode.REPEAT);
        }
        finally
        {
            MemoryUtil.memFree(data);
            pixels.delete();
        }
    }
}
