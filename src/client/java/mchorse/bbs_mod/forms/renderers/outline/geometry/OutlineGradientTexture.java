package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;

import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.List;

/**
 * The gradient as a texture of one row, for a program that only reads the color of the vertices and a texture (the vanilla one of a shader
 * pack): the vertices carry the coordinate along the gradient as the u of their UV, which is interpolated exactly across a face, and the texture
 * (repeating) gives the color of each pixel from the stops, as the own program does. One texture is kept and written again when the stops change;
 * the draws of the outline run on the render thread, one after the other.
 */
final class OutlineGradientTexture
{
    private static final int WIDTH = 512;

    private static Texture gpuTexture;
    private static List<OutlineGradient.Stop> shown;

    private OutlineGradientTexture()
    {}

    /** @return the id of the texture of the gradient, written if the stops are not the ones it holds */
    static int of(OutlineGradient gradient)
    {
        return ofRenderPearl(gradient);
    }

    private static int ofRenderPearl(OutlineGradient gradient)
    {
        if (gpuTexture == null || !gpuTexture.isValid())
        {
            gpuTexture = new Texture();
            gpuTexture.setFormat(TextureFormat.RGBA_U8);
            gpuTexture.setFilter(FilterMode.LINEAR);
            gpuTexture.setWrap(AddressMode.REPEAT);
            shown = null;
        }

        if (!gradient.stops().equals(shown))
        {
            ByteBuffer pixels = MemoryUtil.memAlloc(WIDTH * 4);

            try
            {
                for (int x = 0; x < WIDTH; x++)
                {
                    int argb = gradient.colorAt((x + 0.5F) / WIDTH);

                    pixels.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
                }

                pixels.flip();
                gpuTexture.uploadRawBytes(pixels, WIDTH, 1);
                shown = gradient.stops();
            }
            finally
            {
                MemoryUtil.memFree(pixels);
            }
        }

        return gpuTexture.id;
    }
}
