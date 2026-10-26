package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.thumbnails.FilmThumbnailCapture;
import mchorse.bbs_mod.film.thumbnails.FilmThumbnailCodec;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import java.util.concurrent.CompletableFuture;

/** Coordinates presentation; capture, encoding and widgets have separate owners. */
final class FilmPresentationController
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private final UIFilmPanel panel;
    private Film pending;
    private long request;
    private boolean encoding;
    private boolean waitForPreview;

    FilmPresentationController(UIFilmPanel panel)
    {
        this.panel = panel;
    }

    void initialize(Film film)
    {
        if (film != null && !film.resolution.isConfigured())
        {
            film.resolution.set(BBSSettings.videoSettings.width.get(), BBSSettings.videoSettings.height.get());
        }
    }

    void defaultsChanged()
    {
        Film film = this.panel.getData();
        if (film != null && this.panel.isVisible())
        {
            BaseValue.edit(film.resolution, size -> size.set(BBSSettings.videoSettings.width.get(), BBSSettings.videoSettings.height.get()));
            this.panel.applyPreviewSizeToBBS();
        }
    }

    void saved()
    {
        if (!this.panel.recorder.isExporting())
        {
            this.pending = this.panel.getData();
            this.request++;
            this.waitForPreview = true;
        }
    }

    void capture(Texture texture)
    {
        if (this.encoding || this.pending == null || texture == null || this.panel.recorder.isExporting())
        {
            return;
        }
        if (this.waitForPreview)
        {
            this.waitForPreview = false;
            return;
        }
        Film film = this.pending;
        this.pending = null;
        if (film != this.panel.getData())
        {
            return;
        }
        try
        {
            FilmThumbnailCodec.ImageData pixels = FilmThumbnailCapture.read(texture);
            long revision = this.request;
            this.encoding = true;
            CompletableFuture.supplyAsync(() ->
            {
                try
                {
                    return FilmThumbnailCodec.encode(pixels.rgba(), pixels.width(), pixels.height());
                }
                catch (Exception exception)
                {
                    LOGGER.warn("Could not encode film thumbnail", exception);
                    return null;
                }
            }, Util.getIoWorkerExecutor()).thenAccept(encoded -> MinecraftClient.getInstance().execute(() ->
            {
                this.encoding = false;
                if (encoded != null && this.request == revision && this.panel.getData() == film)
                {
                    this.panel.persistThumbnail(film, encoded);
                }
            }));
        }
        catch (Exception exception)
        {
            LOGGER.warn("Could not capture film thumbnail", exception);
        }
    }

    void openProperties()
    {
        Film film = this.panel.getData();
        UIContext context = this.panel.getContext();
        if (film == null || context == null)
        {
            return;
        }
        this.initialize(film);
        UIFilmDetailsOverlayPanel overlay = new UIFilmDetailsOverlayPanel(film, this.panel::applyPreviewSizeToBBS);
        overlay.onClose(event -> this.panel.save());
        UIOverlay.addOverlay(context, overlay, 380, 0.8F);
    }
}
