package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.RenderQueue;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

/**
 * Renders the films of a queue one after another in the film editor: each one is
 * opened, recorded, and its end starts the next. A manual cancel of a recording
 * drops what is left (see {@link UIFilmRecorder#cancel()}).
 */
final class FilmRenderQueueRunner
{
    /** 60 ticks, so the replay entities and their assets are ready before the first frame. */
    private static final long WARMUP_MS = 3000L;

    private final UIFilmPanel panel;
    private final RenderQueue queue;

    FilmRenderQueueRunner(UIFilmPanel panel, RenderQueue queue)
    {
        this.panel = panel;
        this.queue = queue;
    }

    void start()
    {
        this.next();
    }

    private void next()
    {
        String name = this.queue.poll();

        if (name == null)
        {
            return;
        }

        ContentType.FILMS.getRepository().load(name, (data) ->
        {
            if (!(data instanceof Film film))
            {
                this.fail(name);

                return;
            }

            this.panel.fill(film);

            int duration = film.camera.calculateDuration();

            /* Nothing to record in a film without camera clips */
            if (duration <= 0)
            {
                this.next();

                return;
            }

            UIFilmPanel.applyExportSizeToBBS();
            BBSRendering.scheduleAfterNextExportFrame(() -> this.record(duration));
        });
    }

    private void record(int duration)
    {
        Texture texture = BBSRendering.getTexture();

        this.panel.recorder.onFinish = this::next;
        this.panel.recorder.warmupMs = WARMUP_MS;
        this.panel.recorder.startRecording(duration, texture.id, BBSRendering.getVideoWidth(), BBSRendering.getVideoHeight());
    }

    /** The chain stops, and the message says which film it could not open. */
    private void fail(String name)
    {
        this.queue.clear();

        UIOverlay.addOverlay(this.panel.getContext(), new UIMessageOverlayPanel(UIKeys.GENERAL_ERROR, UIKeys.RENDER_QUEUE_LOAD_ERROR.format(name)));
    }
}
