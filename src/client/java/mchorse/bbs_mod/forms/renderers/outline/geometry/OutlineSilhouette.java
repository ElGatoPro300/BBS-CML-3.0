package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.resources.MultiLink;
import mchorse.bbs_mod.utils.resources.Pixels;

import com.mojang.renderpearl.api.textures.GpuTexture;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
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

        if (!GlState.isOpenGl())
        {
            return ofGameRenderPearl(texture);
        }

        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);

        int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        List<Integer> key = List.of(texture, width, height);
        Integer cached = GAME.get(key);

        if (cached == null)
        {
            cached = width > 0 && height > 0 ? makeGame(width, height) : 0;
            GAME.put(key, cached);
        }

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);

        return cached;
    }

    /** Reads the texels of the texture bound now, and makes the white texture with their alpha. */
    private static int makeGame(int width, int height)
    {
        ByteBuffer data = MemoryUtil.memAlloc(width * height * 4);
        int[] store = pixelStore();


        try
        {
            /* The game leaves the pixel store as its last upload or download needed it (a row length, a skip): the texels are read one row after another, none skipped, or the image comes out
             * sheared and its transparency is somewhere else than the texture's */
            plainPixelStore();
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, data);

            boolean transparent = false;

            for (int i = 0; i < width * height; i++)
            {
                int alpha = data.get(i * 4 + 3) & 255;

                transparent |= alpha < THRESHOLD * 255F;
                data.put(i * 4, (byte) 255).put(i * 4 + 1, (byte) 255).put(i * 4 + 2, (byte) 255);
            }

            return transparent ? upload(data, width, height) : 0;
        }
        finally
        {
            restorePixelStore(store);
            MemoryUtil.memFree(data);
        }
    }

    private static final int[] STORE = {
        GL11.GL_PACK_ROW_LENGTH, GL11.GL_PACK_SKIP_ROWS, GL11.GL_PACK_SKIP_PIXELS, GL11.GL_PACK_ALIGNMENT,
        GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL11.GL_UNPACK_ALIGNMENT
    };

    /** @return the pixel store as it is, to put back */
    private static int[] pixelStore()
    {
        int[] values = new int[STORE.length];

        for (int i = 0; i < STORE.length; i++)
        {
            values[i] = GL11.glGetInteger(STORE[i]);
        }

        return values;
    }

    /** Puts the pixel store the way a plain image is read and written: whole rows, no skip, a byte alignment. */
    private static void plainPixelStore()
    {
        for (int i = 0; i < STORE.length; i++)
        {
            GL11.glPixelStorei(STORE[i], STORE[i] == GL11.GL_PACK_ALIGNMENT || STORE[i] == GL11.GL_UNPACK_ALIGNMENT ? 1 : 0);
        }
    }

    private static void restorePixelStore(int[] values)
    {
        for (int i = 0; i < STORE.length; i++)
        {
            GL11.glPixelStorei(STORE[i], values[i]);
        }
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

        if (GlState.isOpenGl())
        {
            GL11.glDeleteTextures(id);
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
        if (!GlState.isOpenGl())
        {
            Texture texture = new Texture();

            texture.setFormat(TextureFormat.RGBA_U8);
            texture.setFilter(GL11.GL_NEAREST);
            texture.setWrap(GL12.GL_CLAMP_TO_EDGE);
            texture.uploadRawBytes(data, width, height);
            GPU_TEXTURES.put(texture.id, texture);

            return texture.id;
        }

        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int id = GL11.glGenTextures();
        int[] store = pixelStore();

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        plainPixelStore();
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, data);
        restorePixelStore(store);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);

        return id;
    }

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

            return upload(data, pixels.width, pixels.height);
        }
        finally
        {
            MemoryUtil.memFree(data);
            pixels.delete();
        }
    }
}
