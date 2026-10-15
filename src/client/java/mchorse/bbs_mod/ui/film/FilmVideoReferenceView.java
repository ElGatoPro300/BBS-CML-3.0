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

    @Override
    public void setVisible(boolean visible)
    {
        super.setVisible(visible);
        if (!visible)
        {
            BBSModClient.getSounds().stopOwned(this);
        }
    }

    @Override
    public void render(UIContext context)
    {
        this.area.render(context.batcher, Colors.A100);
        if (this.film.recorder.isRecording() || this.film.recorder.isPreparing() || !this.clip.isInside(this.film.getCursor()))
        {
            BBSModClient.getSounds().stopOwned(this);
            return;
        }

        float tick = this.film.getCursor() - this.clip.tick.get();
        if (this.film.isRunning())
        {
            tick += context.getTransition();
        }

        Link link = this.clip.getVideoAt(tick);
        if (link == null)
        {
            BBSModClient.getSounds().stopOwned(this);
            return;
        }

        VideoPlayer player = BBSModClient.getVideos().getPlayer(this, link);
        if (player == null)
        {
            return;
        }

        float seconds = TimeUtils.toSeconds(this.clip.offset.get()) + tick / 20F;
        if (this.clip.loop.get() && player.getDuration() > 0F)
        {
            seconds = ((seconds % player.getDuration()) + player.getDuration()) % player.getDuration();
        }

        Link audio = this.clip.audio.get();
        if (audio != null)
        {
            float gain = this.clip.volume.get() * this.clip.envelope.factorEnabled(this.clip.duration.get(), tick);
            AudioClientClip.syncSound(this, audio, seconds, gain, this.film.isRunning());
        }
        else
        {
            BBSModClient.getSounds().stopOwned(this);
        }

        Texture texture = player.getFrame(Math.max(0F, seconds));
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
