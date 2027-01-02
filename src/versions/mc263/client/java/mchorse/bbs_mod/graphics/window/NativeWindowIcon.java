package mchorse.bbs_mod.graphics.window;

import com.mojang.blaze3d.platform.NativeImage;

import org.lwjgl.sdl.SDLPixels;
import org.lwjgl.sdl.SDLSurface;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_Surface;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;

/**
 * Shares the mod's packaged icon with native SDL3 editor windows.
 */
public final class NativeWindowIcon
{
    private static final Logger LOGGER = LoggerFactory.getLogger("BBS window icon");

    private NativeWindowIcon()
    {}

    public static void apply(long handle)
    {
        try (InputStream stream = NativeWindowIcon.class.getResourceAsStream("/assets/bbs/icon.png"))
        {
            if (stream == null)
            {
                throw new IOException("The packaged BBS mod icon is missing");
            }

            try (NativeImage source = NativeImage.read(stream))
            {
                SDL_Surface surface = SDLSurface.SDL_CreateSurfaceFrom(
                    source.getWidth(),
                    source.getHeight(),
                    SDLPixels.SDL_PIXELFORMAT_ABGR8888,
                    source.getPixelBytes(),
                    source.getWidth() * 4
                );

                if (surface == null)
                {
                    return;
                }

                try
                {
                    SDLVideo.SDL_SetWindowIcon(handle, surface);
                }
                finally
                {
                    SDLSurface.SDL_DestroySurface(surface);
                }
            }
        }
        catch (IOException | RuntimeException error)
        {
            LOGGER.warn("Unable to assign the native BBS window icon", error);
        }
    }
}
