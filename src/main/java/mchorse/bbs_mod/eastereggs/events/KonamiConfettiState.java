package mchorse.bbs_mod.eastereggs.events;

/**
 * Pure domain timeline and deterministic particle kinematics for the Konami Code
 * pixel-art CML cat & confetti celebration.
 */
public class KonamiConfettiState
{
    public static final float TOTAL_DURATION = 4.6F;
    public static final int PARTICLE_COUNT = 44;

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

        float fadeOut = elapsed < 3.7F ? 1F : Math.max(0F, 1F - (elapsed - 3.7F) / (TOTAL_DURATION - 3.7F));

        return new Snapshot(elapsed, fadeOut);
    }

    public static float particleXFactor(int index, float elapsed)
    {
        float base = ((index * 73 + 17) % 100) / 100F;
        float sway = (float) Math.sin(elapsed * (2.2F + (index % 4) * 0.55F) + index) * 0.025F;

        return base + sway;
    }

    public static float particleYFactor(int index, float elapsed)
    {
        float delay = ((index * 19) % 14) * 0.085F;
        float t = elapsed - delay;

        if (t < 0F)
        {
            return -0.2F;
        }

        float speed = 0.28F + ((index * 31) % 10) * 0.032F;

        return -0.10F + t * speed + t * t * 0.06F;
    }

    public static boolean isCatToken(int index)
    {
        return index % 4 == 0;
    }

    public static int confettiColorIndex(int index)
    {
        return index % 6;
    }

    public static float particleSize(int index)
    {
        return isCatToken(index) ? (18F + (index % 3) * 5F) : (5F + (index % 3) * 2F);
    }

    public record Snapshot(float elapsed, float masterAlpha)
    {}
}
