package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.views.MatteCapture;
import mchorse.bbs_mod.ui.film.views.MatteWorld;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageFolderOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.utils.ScreenshotRecorder;

import java.io.File;

/** Takes a picture of the film with the size of its video, and with no background when the video has none. */
final class FilmScreenshot
{
    /** Frames that a transparent picture can take before it is given up. */
    private static final int MAX_FRAMES = 300;

    private final UIFilmPanel panel;
    private boolean busy;
    private boolean resume;
    private int frames;

    FilmScreenshot(UIFilmPanel panel)
    {
        this.panel = panel;
    }

    boolean isBusy()
    {
        return this.busy;
    }

    /** @param output where it is saved, or {@code null} to copy it to the clipboard */
    void take(File output)
    {
        if (this.busy || this.panel.recorder.isExporting())
        {
            return;
        }

        this.busy = true;
        this.frames = 0;
        this.resume = false;

        if (BBSSettings.videoSettings.getTransparentFormat() != null)
        {
            /* It takes some frames, and the picture has to be the one that was seen */
            this.resume = this.panel.isRunning();

            if (this.resume)
            {
                this.panel.togglePlayback();
            }

            BBSModClient.getVideoRecorder().getMatte().open(MatteWorld.of(BBSSettings.videoSettings), false);
        }

        this.waitForFrame(output);
    }

    private void waitForFrame(File output)
    {
        UIFilmPanel.applyExportSizeToBBS();
        BBSRendering.scheduleAfterNextExportFrame(() -> this.onFrame(output));
    }

    private void onFrame(File output)
    {
        MatteCapture matte = BBSModClient.getVideoRecorder().getMatte();
        Texture texture = BBSRendering.getTexture();

        if (matte.isOpen())
        {
            this.frames += 1;

            if (matte.hasFailed() || this.frames > MAX_FRAMES)
            {
                this.finish(matte);
                this.show(new UIMessageOverlayPanel(UIKeys.GENERAL_ERROR, UIKeys.FILM_SCREENSHOT_TRANSPARENT_ERROR));

                return;
            }

            if (!matte.isReady() || !this.hasExportSize(matte.getTexture()))
            {
                this.waitForFrame(output);

                return;
            }

            texture = matte.getTexture();
        }

        ScreenshotRecorder recorder = BBSModClient.getScreenshotRecorder();

        try
        {
            recorder.takeScreenshot(output, texture.id, BBSRendering.getVideoWidth(), BBSRendering.getVideoHeight());
        }
        finally
        {
            this.finish(matte);
        }

        this.show(new UIMessageFolderOverlayPanel(UIKeys.FILM_SCREENSHOT_TITLE, UIKeys.FILM_SCREENSHOT_DESCRIPTION, recorder.getScreenshots()));
    }

    /** The size of the preview can come back while the picture gets ready. */
    private boolean hasExportSize(Texture texture)
    {
        return texture.width == BBSRendering.getVideoWidth() && texture.height == BBSRendering.getVideoHeight();
    }

    private void finish(MatteCapture matte)
    {
        matte.close();
        this.busy = false;
        this.panel.restorePreviewSize();

        if (this.resume && !this.panel.isRunning())
        {
            this.panel.togglePlayback();
        }
    }

    private void show(UIOverlayPanel overlay)
    {
        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (menu != null)
        {
            UIOverlay.addOverlay(menu.context, overlay);
        }
    }
}
