package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.mixin.client.SpriteAtlasTextureAccessor;
import mchorse.bbs_mod.mixin.client.SpriteContentsAccessor;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuTexture;

import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * The silhouette of an animated sprite (a {@code .mcmeta} with frames) for the flat outline of an item. The quads of an animated sprite keep one UV rectangle and the game rewrites the
 * atlas in place every frame, so the field of the silhouette (made once, from the atlas as it was then) would keep the shape of whatever frame was showing. This makes one image of the
 * size of the sprite for it, where each texel has the color and alpha of the frame that is most opaque there: the union of the shapes of all its frames, so the outline holds every one
 * and nothing is rebuilt when the frame changes. A sprite with one frame has none (the atlas is enough). Render thread only.
 */
final class OutlineAnimatedSprites
{
    /* The texture of the union of a sprite (0: it cannot be made) by the id of the sprite; freed by release */
    private static final Map<Identifier, Integer> CACHE = new HashMap<>();

    private OutlineAnimatedSprites()
    {}

    /** The image of the sprite and the UV of the quad inside it (0 to 1 over the sprite). */
    record Union(OutlineFlatImage image, float[] uvXY)
    {}

    /**
     * @param uvXY the UV in the atlas of the corners of a flat quad (top left, top right, bottom left, bottom right)
     * @return the union of the frames of the sprite the quad reads, or {@code null} when the sprite is not animated or cannot be found
     */
    static Union of(float[] uvXY)
    {
        return of(uvXY, false);
    }

    /**
     * The same for any sprite, also one that is not animated: the image of a sprite of its own, cut from the atlas, so the field of its silhouette (see {@link OutlineFlatField}) is made at the
     * size of the sprite and not of the whole atlas (a sprite of 16 texels in an atlas of 1024 got a field of 4 pixels, which the width of its outline did not show in).
     */
    static Union ofAny(float[] uvXY)
    {
        return of(uvXY, true);
    }

    private static Union of(float[] uvXY, boolean any)
    {
        TextureAtlasSprite sprite = spriteAt(uvXY);

        if (sprite == null)
        {
            return null;
        }

        SpriteContents contents = sprite.contents();
        int[] frames = contents.getUniqueFrames().intStream().toArray();

        if (frames.length < (any ? 1 : 2))
        {
            return null;
        }

        Integer id = CACHE.get(contents.name());

        if (id == null)
        {
            /* A sprite that is not animated is cut out of the texture of the atlas on the GPU: the image of its contents is not kept once it is uploaded */
            id = frames.length < 2 ? makeFromAtlas(sprite, contents) : make(contents, frames);
            CACHE.put(contents.name(), id);
        }

        if (id == 0)
        {
            return null;
        }

        float du = sprite.getU1() - sprite.getU0();
        float dv = sprite.getV1() - sprite.getV0();
        float[] local = new float[8];

        for (int i = 0; i < 4; i++)
        {
            local[i * 2] = (uvXY[i * 2] - sprite.getU0()) / du;
            local[i * 2 + 1] = (uvXY[i * 2 + 1] - sprite.getV0()) / dv;
        }

        return new Union(new OutlineFlatImage(id, contents.width(), contents.height()), local);
    }

    /** @return the sprite of the atlas of the blocks that holds the middle of the rectangle, or {@code null} */
    private static TextureAtlasSprite spriteAt(float[] uvXY)
    {
        TextureAtlas texture = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(TextureAtlas.LOCATION_BLOCKS);

        float u = (uvXY[0] + uvXY[2] + uvXY[4] + uvXY[6]) / 4F;
        float v = (uvXY[1] + uvXY[3] + uvXY[5] + uvXY[7]) / 4F;

        for (TextureAtlasSprite sprite : ((SpriteAtlasTextureAccessor) (Object) texture).bbs$sprites().values())
        {
            if (u >= sprite.getU0() && u <= sprite.getU1() && v >= sprite.getV0() && v <= sprite.getV1())
            {
                return sprite;
            }
        }

        return null;
    }

    /** @return the texture of the union of the frames, or 0 when the image of the sprite cannot be read */
    private static int make(SpriteContents contents, int[] frames)
    {
        NativeImage image = ((SpriteContentsAccessor) (Object) contents).bbs$image();
        int width = contents.width();
        int height = contents.height();

        if (image == null || width <= 0 || height <= 0)
        {
            return 0;
        }

        /* The frames are laid out in a grid of the size of the sprite: the index of a frame is its position, row by row */
        int columns = Math.max(1, image.getWidth() / width);
        ByteBuffer data = MemoryUtil.memAlloc(width * height * 4);

        try
        {
            for (int y = 0; y < height; y++)
            {
                for (int x = 0; x < width; x++)
                {
                    int best = 0;
                    int alpha = 0;

                    for (int frame : frames)
                    {
                        int px = frame % columns * width + x;
                        int py = frame / columns * height + y;

                        if (px >= image.getWidth() || py >= image.getHeight())
                        {
                            continue;
                        }

                        int color = image.getPixel(px, py);

                        if ((color >>> 24) > alpha)
                        {
                            alpha = color >>> 24;
                            best = color;
                        }
                    }

                    int at = (y * width + x) * 4;

                    /* NativeImage#getColorArgb returns ARGB; write RGBA bytes for GL_RGBA upload */
                    data.put(at, (byte) (best >> 16 & 255)).put(at + 1, (byte) (best >> 8 & 255)).put(at + 2, (byte) (best & 255)).put(at + 3, (byte) alpha);
                }
            }

            return OutlineSilhouette.upload(data, width, height);
        }
        catch (RuntimeException exception)
        {
            return 0;
        }
        finally
        {
            MemoryUtil.memFree(data);
        }
    }

    /** @return the texture of a sprite of its own, cut out of the atlas of the blocks, or 0 when it cannot be made */
    private static int makeFromAtlas(TextureAtlasSprite sprite, SpriteContents contents)
    {
        int width = contents.width();
        int height = contents.height();
        int atlas = ShaderDrawScope.getTextureGlId(TextureAtlas.LOCATION_BLOCKS);

        if (atlas <= 0 || width <= 0 || height <= 0)
        {
            return 0;
        }

        if (!GlState.isOpenGl())
        {
            return makeFromAtlasRenderPearl(sprite, atlas, width, height);
        }

        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        ByteBuffer whole = null;
        ByteBuffer data = null;

        try
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, atlas);

            int atlasWidth = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int atlasHeight = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);

            if (atlasWidth <= 0 || atlasHeight <= 0)
            {
                return 0;
            }

            whole = MemoryUtil.memAlloc(atlasWidth * atlasHeight * 4);
            data = MemoryUtil.memAlloc(width * height * 4);

            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, whole);

            int x0 = Math.round(sprite.getU0() * atlasWidth);
            int y0 = Math.round(sprite.getV0() * atlasHeight);

            for (int y = 0; y < height; y++)
            {
                for (int x = 0; x < width; x++)
                {
                    int from = ((y0 + y) * atlasWidth + x0 + x) * 4;
                    int at = (y * width + x) * 4;

                    for (int channel = 0; channel < 4; channel++)
                    {
                        data.put(at + channel, from + channel < whole.limit() ? whole.get(from + channel) : 0);
                    }
                }
            }

            return OutlineSilhouette.upload(data, width, height);
        }
        catch (RuntimeException exception)
        {
            return 0;
        }
        finally
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);

            if (whole != null)
            {
                MemoryUtil.memFree(whole);
            }

            if (data != null)
            {
                MemoryUtil.memFree(data);
            }
        }
    }

    private static int makeFromAtlasRenderPearl(TextureAtlasSprite sprite, int atlas, int width, int height)
    {
        GpuTexture gpu = GpuTextureRegistry.resolveTexture(atlas);
        Pixels pixels = Texture.pixelsFromGpuTexture(gpu);

        if (pixels == null)
        {
            return 0;
        }

        ByteBuffer data = MemoryUtil.memAlloc(width * height * 4);

        try
        {
            ByteBuffer whole = pixels.getBuffer();
            int atlasWidth = pixels.width;
            int atlasHeight = pixels.height;
            int x0 = Math.round(sprite.getU0() * atlasWidth);
            int y0 = Math.round(sprite.getV0() * atlasHeight);

            for (int y = 0; y < height; y++)
            {
                for (int x = 0; x < width; x++)
                {
                    int from = ((y0 + y) * atlasWidth + x0 + x) * 4;
                    int at = (y * width + x) * 4;

                    for (int channel = 0; channel < 4; channel++)
                    {
                        data.put(at + channel, from + channel < whole.limit() ? whole.get(from + channel) : 0);
                    }
                }
            }

            return OutlineSilhouette.upload(data, width, height);
        }
        finally
        {
            MemoryUtil.memFree(data);
            pixels.delete();
        }
    }

    /** Frees the images (a resource reload): they are made again when a form asks. */
    static void release()
    {
        for (int id : CACHE.values())
        {
            OutlineSilhouette.deleteTexture(id);
        }

        CACHE.clear();
    }
}
