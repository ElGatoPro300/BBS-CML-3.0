package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** A video plane. Playback values are independent of the decoder and game clock. */
public class VideoForm extends BillboardForm
{
    public final ValueBoolean playing = new ValueBoolean("playing", true);
    public final ValueBoolean loop = new ValueBoolean("loop", true);
    public final ValueFloat playbackSpeed = new ValueFloat("playback_speed", 1F);
    public final ValueFloat videoOffset = new ValueFloat("video_offset", 0F);

    public VideoForm()
    {
        this.add(this.playing);
        this.add(this.loop);
        this.add(this.playbackSpeed);
        this.add(this.videoOffset);
    }

    @Override
    public String getDefaultDisplayName()
    {
        return this.texture.get() == null ? this.getFormId() : this.texture.get().toString();
    }

    /** Offset and timeline time use ticks; the decoder uses seconds. */
    public float getVideoSeconds(float ticks, float duration)
    {
        float seconds = (this.videoOffset.get() + (this.playing.get() ? ticks * this.playbackSpeed.get() : 0F)) / 20F;

        if (!Float.isFinite(seconds))
        {
            return 0F;
        }

        if (this.loop.get() && duration > 0F)
        {
            seconds = ((seconds % duration) + duration) % duration;
        }

        return Math.max(0F, seconds);
    }
}
