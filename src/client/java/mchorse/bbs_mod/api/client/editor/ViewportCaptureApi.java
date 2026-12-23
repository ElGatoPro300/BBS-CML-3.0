package mchorse.bbs_mod.api.client.editor;

import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.thumbnails.FilmThumbnailCapture;
import mchorse.bbs_mod.film.thumbnails.FilmThumbnailCodec;

import net.minecraft.util.Util;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.CompletableFuture;

/** Pictures of the scene of the film editor, without its interface. */
@Experimental
public final class ViewportCaptureApi
{
    private static final int MAX_EDGE = 4096;

    /**
     * Reads the last frame that the film viewport drew. After {@link FilmEditorApi#setTick(int)} or an edit wait for a
     * couple of frames, or the picture is the one from before.
     *
     * <p>Call it on the client thread. The PNG is encoded on another one, where the future completes.</p>
     *
     * @param maxEdge the longest side of the picture in pixels; it is never enlarged
     */
    public static CompletableFuture<byte[]> capture(int maxEdge)
    {
        if (maxEdge < 1 || maxEdge > MAX_EDGE)
        {
            throw new IllegalArgumentException("The size must be from 1 to " + MAX_EDGE);
        }

        FilmEditorApi.requireIdle(FilmEditorApi.requireShowing());

        FilmThumbnailCodec.ImageData pixels = FilmThumbnailCapture.read(BBSRendering.getTexture(), maxEdge);

        return CompletableFuture.supplyAsync(() ->
        {
            try
            {
                return FilmThumbnailCodec.toPng(pixels);
            }
            catch (IOException exception)
            {
                throw new UncheckedIOException(exception);
            }
        }, Util.getIoWorkerExecutor());
    }

    private ViewportCaptureApi()
    {}
}
