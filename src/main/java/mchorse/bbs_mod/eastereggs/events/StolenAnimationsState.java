package mchorse.bbs_mod.eastereggs.events;

/**
 * Pure domain timeline and animation math for the ominous emerald
 * "stolen animations" cinematic easter egg overlay.
 */
public class StolenAnimationsState
{
    public static final float TOTAL_DURATION = 6.2F;
    public static final int EMBER_COUNT = 22;

    private static final float FADE_IN_END = 0.65F;
    private static final float QUOTE_START = 0.70F;
    private static final float QUOTE_END = 3.10F;
    private static final float FADE_OUT_START = 5.10F;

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

        float fadeIn = smoothstep(0F, FADE_IN_END, elapsed);
        float fadeOut = elapsed < FADE_OUT_START
            ? 1F
            : 1F - smoothstep(FADE_OUT_START, TOTAL_DURATION, elapsed);
        float masterAlpha = fadeIn * fadeOut;

        float emblemScale = 0.86F + 0.14F * smoothstep(0F, 1.4F, elapsed);
        float pulse = 0.82F + 0.18F * (float) Math.sin(elapsed * 3.0F);
        float quoteProgress = clamp01((elapsed - QUOTE_START) / (QUOTE_END - QUOTE_START));
        float lineExpand = smoothstep(0.35F, 1.15F, elapsed);

        return new Snapshot(elapsed, masterAlpha, emblemScale, pulse, quoteProgress, lineExpand);
    }

    public static float emberXFactor(int index, float elapsed)
    {
        float base = ((index * 59 + 11) % 100) / 100F;
        float drift = (float) Math.sin(elapsed * 1.4F + index * 1.3F) * 0.015F;

        return base + drift;
    }

    public static float emberYFactor(int index, float elapsed)
    {
        float startY = 0.45F + ((index * 29) % 55) / 100F;
        float speed = 0.06F + ((index * 17) % 8) * 0.014F;

        return startY - elapsed * speed;
    }

    public static float emberSize(int index)
    {
        return 2F + (index % 3);
    }

    private static float clamp01(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }

    private static float smoothstep(float edge0, float edge1, float x)
    {
        float t = clamp01((x - edge0) / (edge1 - edge0));

        return t * t * (3F - 2F * t);
    }

    public record Snapshot(
        float elapsed,
        float masterAlpha,
        float emblemScale,
        float pulse,
        float quoteProgress,
        float lineExpand
    )
    {}
}
