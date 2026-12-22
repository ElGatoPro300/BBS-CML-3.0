package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.AudioClientClip;
import mchorse.bbs_mod.camera.clips.misc.VideoClip;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.video.VideoPlayer;

/** Editor-only video transport. It never contributes overlays or export audio. */
final class FilmVideoReferenceView extends UIElement
{
    private final UIFilmPanel film;
    final VideoClip clip;

    FilmVideoReferenceView(UIFilmPanel film, VideoClip clip)
    {
        this.film = film;
        this.clip = clip;
        this.mouseEventPropagataion(EventPropagation.BLOCK_INSIDE);
        this.context(menu ->
        {
            if (this.clip.referenceDocked.get())
            {
                menu.action(Icons.EDITOR, UIKeys.DOCK_DETACH,
                    () -> BaseValue.edit(this.clip.referenceDocked, value -> value.set(false)));
            }
            menu.action(Icons.CLOSE, UIKeys.GENERAL_CLOSE,
                () -> BaseValue.edit(this.clip.referenceHidden, value -> value.set(true)));
        });
    }

    IKey title()
    {
        return () -> UIKeys.FILM_VIDEO_REFERENCE.format(this.clip.audio.get() == null ? "" : this.clip.audio.get().path).get();
    }

    void release()
    {
        BBSModClient.getSounds().stopOwned(this);
        BBSModClient.getVideos().release(this);
    }

    /**
     * Keeps the sound on the timeline once a frame, apart from the drawing: a docked reference is still
     * heard behind another tab or with the interface hidden. Only a collapsed floating window is silent.
     */
    void syncAudio(UIContext context)
    {
        boolean collapsed = !this.clip.referenceDocked.get() && this.clip.referenceCollapsed.get();
        Link audio = this.clip.audio.get();
        float tick = this.getTick(context);
        Link link = this.isShown() && !collapsed ? this.clip.getVideoAt(tick) : null;

        if (audio == null || link == null)
        {
            BBSModClient.getSounds().stopOwned(this);

            return;
        }

        float duration = 0F;

        if (this.clip.loop.get())
        {
            /* The metadata player: asking for the owned one would keep a hidden video decoding */
            VideoPlayer metadata = BBSModClient.getVideos().get(link);

            if (metadata != null)
            {
                metadata.ensureProbed();
                duration = metadata.getDuration();
            }
        }

        float gain = this.clip.volume.get() * this.clip.envelope.factorEnabled(this.clip.duration.get(), tick);

        AudioClientClip.syncSound(this, audio, this.getSeconds(tick, duration), gain, this.film.isRunning());
    }

    private boolean isShown()
    {
        return !this.film.recorder.isExporting() && this.clip.isInside(this.film.getCursor());
    }

    private float getTick(UIContext context)
    {
        float tick = this.film.getCursor() - this.clip.tick.get();

        return this.film.isRunning() ? tick + context.getTransition() : tick;
    }

    private float getSeconds(float tick, float duration)
    {
        float seconds = TimeUtils.toSeconds(this.clip.offset.get()) + tick / 20F;

        if (this.clip.loop.get() && duration > 0F)
        {
            seconds = ((seconds % duration) + duration) % duration;
        }

        return seconds;
    }

    @Override
    public void render(UIContext context)
    {
        this.area.render(context.batcher, Colors.A100);

        float tick = this.getTick(context);
        Link link = this.isShown() ? this.clip.getVideoAt(tick) : null;

        if (link == null)
        {
            return;
        }

        VideoPlayer player = BBSModClient.getVideos().getPlayer(this, link);
        if (player == null)
        {
            return;
        }

        Texture texture = player.getFrame(Math.max(0F, this.getSeconds(tick, player.getDuration())));
        if (texture == null || texture.width <= 0 || texture.height <= 0)
        {
            return;
        }

        float scale = Math.min(this.area.w / (float) texture.width, this.area.h / (float) texture.height);
        int width = Math.round(texture.width * scale);
        int height = Math.round(texture.height * scale);
        context.batcher.clip(this.area, context);
        context.batcher.texturedBox(texture.id, Colors.WHITE, this.area.mx(width), this.area.my(height), width, height,
            0, 0, texture.width, texture.height, texture.width, texture.height);
        context.batcher.unclip(context);
    }
}
