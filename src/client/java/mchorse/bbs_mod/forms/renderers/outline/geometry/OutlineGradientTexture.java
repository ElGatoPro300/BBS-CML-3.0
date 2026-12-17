package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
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

    private static int texture;
    private static Texture gpuTexture;
    private static List<OutlineGradient.Stop> shown;

    private OutlineGradientTexture()
    {}

    /** @return the id of the texture of the gradient, written if the stops are not the ones it holds */
    static int of(OutlineGradient gradient)
    {
        if (!GlState.isOpenGl())
        {
            return ofRenderPearl(gradient);
        }

        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        if (texture == 0)
        {
            texture = GL11.glGenTextures();
            shown = null;
        }

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);

        if (!gradient.stops().equals(shown))
        {
            ByteBuffer pixels = MemoryUtil.memAlloc(WIDTH * 4);
            /* The state of the upload that another piece of code (a shader pack, a mod) may have left set: a buffer bound as the source of the pixels would read the pointer as an
             * offset into it, and a row length or a skip would read past the 2 KB written; the driver then faults (a crash of the JVM, as when a shader pack is switched) */
            int unpackBuffer = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
            int[] unpack = {GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT), GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH), GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS), GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS),
                GL11.glGetInteger(GL12.GL_UNPACK_IMAGE_HEIGHT), GL11.glGetInteger(GL12.GL_UNPACK_SKIP_IMAGES)};

            GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GL11.glPixelStorei(GL12.GL_UNPACK_IMAGE_HEIGHT, 0);
            GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_IMAGES, 0);

            try
            {
                for (int x = 0; x < WIDTH; x++)
                {
                    int argb = gradient.colorAt((x + 0.5F) / WIDTH);

                    pixels.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
                }

                pixels.flip();
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, WIDTH, 1, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            }
            finally
            {
                MemoryUtil.memFree(pixels);
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, unpack[0]);
                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, unpack[1]);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, unpack[2]);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, unpack[3]);
                GL11.glPixelStorei(GL12.GL_UNPACK_IMAGE_HEIGHT, unpack[4]);
                GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_IMAGES, unpack[5]);
                GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, unpackBuffer);
            }

            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
            shown = gradient.stops();
        }

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);

        return texture;
    }

    private static int ofRenderPearl(OutlineGradient gradient)
    {
        if (gpuTexture == null || !gpuTexture.isValid())
        {
            gpuTexture = new Texture();
            gpuTexture.setFormat(TextureFormat.RGBA_U8);
            gpuTexture.setFilter(GL11.GL_LINEAR);
            gpuTexture.setWrap(GL11.GL_REPEAT);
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
