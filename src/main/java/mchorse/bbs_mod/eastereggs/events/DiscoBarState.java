package mchorse.bbs_mod.eastereggs.events;

/**
 * Pure domain timer for the brief Disco Mode rainbow flash across the top bar.
 */
public class DiscoBarState
{
    public static final float TOTAL_DURATION = 3.4F;

    private boolean active;
    private long startNanos;

    public void trigger(long nowNanos)
    {
        this.active = true;
        this.startNanos = nowNanos;
    }

    public void stop()
    {
        this.active = false;
    }

    public Snapshot sample(long nowNanos)
    {
        if (!this.active)
        {
            return null;
        }

        float elapsed = (nowNanos - this.startNanos) / 1_000_000_000F;

        if (elapsed < 0F)
        {
            elapsed = 0F;
        }

        if (elapsed >= TOTAL_DURATION)
        {
            this.active = false;

            return null;
        }

        float fadeIn = Math.min(1F, elapsed / 0.25F);
        float fadeOut = elapsed < 2.6F ? 1F : Math.max(0F, 1F - (elapsed - 2.6F) / (TOTAL_DURATION - 2.6F));
        float phase = elapsed * 2.2F;

        return new Snapshot(phase, fadeIn * fadeOut);
    }

    public record Snapshot(float phase, float alpha)
    {}
}
