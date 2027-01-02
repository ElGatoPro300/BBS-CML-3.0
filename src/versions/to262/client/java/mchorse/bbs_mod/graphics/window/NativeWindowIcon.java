package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.platform.NativeImages;

import com.mojang.blaze3d.platform.NativeImage;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.system.MemoryStack;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

/** Shares the mod's packaged icon with native editor windows. */
final class NativeWindowIcon
{
    private static final Logger LOGGER = LoggerFactory.getLogger("BBS window icon");

    private NativeWindowIcon()
    {}

    static void apply(long handle)
    {
        try (InputStream stream = NativeWindowIcon.class.getResourceAsStream("/assets/bbs/icon.png"))
        {
            if (stream == null)
            {
                throw new IOException("The packaged BBS mod icon is missing");
            }

            try (NativeImage source = NativeImage.read(NativeImage.Format.RGBA, stream);
                MemoryStack stack = MemoryStack.stackPush())
            {
                GLFWImage.Buffer icons = GLFWImage.malloc(2, stack);
                write(icons.get(0), source, 32, stack);
                write(icons.get(1), source, 64, stack);
                GLFW.glfwSetWindowIcon(handle, icons);
            }
        }
        catch (IOException | RuntimeException error)
        {
            LOGGER.warn("Unable to assign the native BBS window icon", error);
        }
    }

    private static void write(GLFWImage icon, NativeImage source, int size, MemoryStack stack)
    {
        try (NativeImage scaled = new NativeImage(NativeImage.Format.RGBA, size, size, false))
        {
            source.resizeSubRectTo(0, 0, source.getWidth(), source.getHeight(), scaled);
            ByteBuffer pixels = stack.malloc(size * size * 4);

            for (int y = 0; y < size; y++)
            {
                for (int x = 0; x < size; x++)
                {
                    int color = NativeImages.argb(scaled, x, y);
                    pixels.put((byte) (color >> 16));
                    pixels.put((byte) (color >> 8));
                    pixels.put((byte) color);
                    pixels.put((byte) (color >> 24));
                }
            }

            pixels.flip();
            icon.set(size, size, pixels);
        }
    }
}
