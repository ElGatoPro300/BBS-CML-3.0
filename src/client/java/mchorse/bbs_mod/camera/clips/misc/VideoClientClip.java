package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.video.VideoPlayer;

import java.util.List;

public class VideoClientClip extends VideoClip
{
    @Override
    public boolean isGlobal()
    {
        return true;
    }

    @Override
    public void shutdown(ClipContext context)
    {
        BBSModClient.getSounds().stopOwned(this);
        BBSModClient.getVideos().release(this.overlay);
    }

    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        /* Reference windows belong to the editor, never to the camera or exported audio. */
        if (this.global.get())
        {
            BBSModClient.getSounds().stopOwned(this);

            return;
        }

        this.overlayContext = context;

        try
        {
            this.applyClipOverlays(context, position);
        }
        finally
        {
            this.overlayContext = null;
        }
    }

    private void applyClipOverlays(ClipContext context, Position position)
    {
        float t = context.relativeTick + context.transition;
        Link link = this.getVideoAt(t);

        if (link == null)
        {
            return;
        }

        float factor = this.envelope.factorEnabled(this.duration.get(), t);
        float tickTime = t / 20F;

        /* A video clip is GLOBAL (inherited from the audio clip, whose player has to be
         * kept paused and in sync outside the clip too), so applyClip runs on every tick
         * of the film. Only the SOUND wants that: the picture must not be drawn outside
         * the clip, and the decoder must not be kept awake by ticks that don't show it. */
        boolean inside = tickTime >= 0F && context.relativeTick < this.duration.get();
        float loopSeconds = 0F;

        if (this.loop.get() && inside)
        {
            /* The clip's OWN player, the one that decodes for it - the link-keyed
             * player is metadata only and never gets probed by anybody. */
            VideoPlayer player = BBSModClient.getVideos().getPlayer(this.overlay, link);

            if (player != null && player.isValid())
            {
                loopSeconds = player.getDuration();
            }
        }

        AudioClientClip.scheduleAudio(context, this, this.volume.get() * factor, loopSeconds);

        if (!inside)
        {
            return;
        }

        float alpha = (float) MathUtils.clamp(this.valueDouble(this.opacity, this.uniform.opacity, t, 1D), ImageClip.OPACITY_MIN, ImageClip.OPACITY_MAX) * factor;

        if (alpha <= 0F)
        {
            return;
        }

        List<ImageOverlay> images = ImageClip.getImages(context);
        Color calculatedColor = this.valueColor(this.color, this.uniform.color, t, Color.white());
        float seconds = TimeUtils.toSeconds(this.offset.get()) + tickTime;

        if (loopSeconds > 0F)
        {
            seconds = seconds % loopSeconds;

            if (seconds < 0F)
            {
                seconds += loopSeconds;
            }
        }

        this.overlay.updateTexture(
            link,
            this.valueBoolean(this.linear, this.uniform.linear, t, false),
            this.valueBoolean(this.mipmap, this.uniform.mipmap, t, false),
            this.valueBoolean(this.resizeCrop, this.uniform.resizeCrop, t, false),
            this.crop.get(),
            calculatedColor,
            (float) this.valueDouble(this.offsetX, this.uniform.offsetX, t, 0D),
            (float) this.valueDouble(this.offsetY, this.uniform.offsetY, t, 0D),
            (float) this.valueDouble(this.rotationX, this.uniform.rotationX, t, 0D),
            (float) this.valueDouble(this.rotationY, this.uniform.rotationY, t, 0D),
            (float) this.valueDouble(this.rotation, this.uniform.rotation, t, 0D),
            this.blendMode.get()
        );

        this.overlay.updateLayout(
            (float) this.valueDouble(this.x, this.uniform.x, t, 0D),
            (float) this.valueDouble(this.y, this.uniform.y, t, 0D),
            (float) this.valueDouble(this.width, this.uniform.width, t, 75D),
            (float) this.valueDouble(this.height, this.uniform.height, t, 75D),
            (float) this.valueDouble(this.anchorX, this.uniform.anchorX, t, 0.5D),
            (float) this.valueDouble(this.anchorY, this.uniform.anchorY, t, 0.5D),
            (float) this.valueDouble(this.windowX, this.uniform.windowX, t, 0.5D),
            (float) this.valueDouble(this.windowY, this.uniform.windowY, t, 0.5D),
            alpha
        );

        this.overlay.updateVideo(link, seconds);
        this.overlay.renderOrder = context.count;
        images.add(this.overlay);
    }

    @Override
    protected Clip create()
    {
        return new VideoClientClip();
    }
}
