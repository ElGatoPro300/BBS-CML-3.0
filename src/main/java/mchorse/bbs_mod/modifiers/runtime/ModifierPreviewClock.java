package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.utils.MathUtils;

/**
 * Session-only playback time for the form editor modifier preview. Holds playback
 * state and tick arithmetic only; it is never serialized with forms or films.
 */
public class ModifierPreviewClock
{
    public static final float DEFAULT_WINDOW = 1200F;

    private static final float MAX_DELTA = 100F;

    private boolean playing;
    private float time;
    private float window = DEFAULT_WINDOW;

    public boolean isPlaying()
    {
        return this.playing;
    }

    public float getTime()
    {
        return this.time;
    }

    public float getWindow()
    {
        return this.window;
    }

    /**
     * Time shown by the scrub playhead, which stops at the window end while
     * {@link #getTime()} keeps counting.
     */
    public float visibleTime()
    {
        return Math.min(this.time, this.window);
    }

    public void advance(float delta)
    {
        if (this.playing)
        {
            this.time = Math.max(0F, this.time + MathUtils.clamp(delta, -MAX_DELTA, MAX_DELTA));
        }
    }

    public void play()
    {
        this.playing = true;
    }

    public void pause()
    {
        this.playing = false;
    }

    public void toggle()
    {
        this.playing = !this.playing;
    }

    public void restart()
    {
        this.time = 0F;
    }

    public void setTime(float time)
    {
        this.time = Math.max(0F, time);
    }

    public void setWindow(float window)
    {
        this.window = Math.max(1F, window);
    }
}
