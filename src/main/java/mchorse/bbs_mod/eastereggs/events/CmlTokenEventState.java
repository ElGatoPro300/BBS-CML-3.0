package mchorse.bbs_mod.eastereggs.events;

/**
 * Pure domain timeline and animation math for the golden CML Token reveal banner.
 */
public class CmlTokenEventState
{
    public static final float TOTAL_DURATION = 5.4F;
    public static final int SPARK_COUNT = 18;

    private static final float IMPACT_START = 0.22F;
    private static final float IMPACT_SETTLE_START = 1.65F;
    private static final float IMPACT_SETTLE_END = 2.25F;
    private static final float FADE_OUT_START = 4.65F;

    private boolean active;
    private long startNanos;

    public boolean isActive()
    {
        return this.active;
    }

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

        float masterAlpha = elapsed < FADE_OUT_START
            ? 1F
            : 1F - smoothstep(FADE_OUT_START, TOTAL_DURATION, elapsed);

        /* Initial hollow square burst (0.0s - 0.52s) */
        float diamondT = clamp01(elapsed / 0.52F);
        float diamondScale = 0.25F + easeOutCubic(diamondT) * 2.15F;
        float diamondAlpha = (elapsed < 0.52F) ? (1F - easeInQuad(diamondT)) : 0F;

        /* Bright golden flash peak right when token slams in */
        float flashAlpha = 0F;

        if (elapsed < 0.65F)
        {
            float rise = clamp01(elapsed / 0.18F);
            float fall = 1F - smoothstep(0.18F, 0.65F, elapsed);

            flashAlpha = rise * fall * 0.48F;
        }

        /* Token scale & vertical travel: huge center impact -> compact top-center emblem */
        float popT = clamp01((elapsed - 0.08F) / 0.36F);
        float settleT = smoothstep(IMPACT_SETTLE_START, IMPACT_SETTLE_END, elapsed);

        float impactScale = easeOutBack(popT) * 1.38F;
        float tokenScale = lerp(impactScale, 0.72F, settleT);
        float tokenAlpha = clamp01(popT * 2.5F) * masterAlpha;
        float tokenTiltDeg = (float) Math.sin(elapsed * 4.5F) * lerp(4.5F, 1.5F, settleT);
        float tokenYOffsetFactor = lerp(0.0F, -0.05F, settleT);

        /* Expanding golden shockwave on impact */
        float ringT = clamp01((elapsed - 0.06F) / 0.65F);
        float shockwaveScale = 0.35F + easeOutCubic(ringT) * 2.65F;
        float shockwaveAlpha = (ringT > 0F && ringT < 1F) ? (1F - easeInQuad(ringT)) * 0.85F : 0F;

        /* Giant dramatic sliding background text ("TOKEN CML") behind the token */
        float giantDuration = (IMPACT_SETTLE_END + 0.15F) - IMPACT_START;
        float giantRawT = clamp01((elapsed - IMPACT_START) / giantDuration);
        /* Fast entry from left, slow cinematic glide behind token, smooth exit to right */
        float giantSlideT = 0.5F * giantRawT + 0.5F * easeInOutCubic(giantRawT);
        float giantIn = clamp01((elapsed - IMPACT_START) / 0.25F);
        float giantOut = 1F - smoothstep(IMPACT_SETTLE_START + 0.15F, IMPACT_SETTLE_END + 0.15F, elapsed);
        float giantAlpha = easeOutCubic(giantIn) * giantOut * masterAlpha;
        float giantScale = lerp(1.12F, 1.0F, easeOutCubic(giantIn));

        /* Dark banner with golden wings below token */
        float bannerIn = clamp01((elapsed - 0.28F) / 0.26F);
        float bannerScaleX = 0.45F + 0.55F * easeOutBack(bannerIn);
        float bannerAlpha = clamp01(bannerIn * 2.2F) * masterAlpha;
        float bannerLiftPx = (1F - masterAlpha) * -14F;

        /* Rotating golden rays behind token */
        float raysAlpha = lerp(0.92F, 0.38F, settleT) * clamp01(elapsed / 0.22F) * masterAlpha;
        float raysAngleDeg = elapsed * 22F;

        /* Gloss sweep across banner */
        float sheenProgress = (elapsed * 0.58F) % 1.4F;

        /* Outward golden sparks */
        float sparkBurstT = clamp01((elapsed - 0.10F) / 1.35F);

        return new Snapshot(
            elapsed,
            masterAlpha,
            diamondScale,
            diamondAlpha,
            flashAlpha,
            shockwaveScale,
            shockwaveAlpha,
            tokenScale,
            tokenAlpha,
            tokenTiltDeg,
            tokenYOffsetFactor,
            giantScale,
            giantAlpha,
            giantSlideT,
            bannerScaleX,
            bannerAlpha,
            bannerLiftPx,
            raysAlpha,
            raysAngleDeg,
            sheenProgress,
            sparkBurstT,
            settleT
        );
    }

    public static float sparkAngle(int index)
    {
        return (float) ((Math.PI * 2D * index) / SPARK_COUNT) + (index % 3) * 0.11F;
    }

    public static float sparkSpeed(int index)
    {
        return 0.65F + ((index * 37) % 10) * 0.095F;
    }

    public static float sparkSize(int index)
    {
        return 2.5F + (index % 4) * 1.15F;
    }

    private static float clamp01(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }

    private static float lerp(float a, float b, float t)
    {
        return a + (b - a) * t;
    }

    private static float smoothstep(float edge0, float edge1, float x)
    {
        float t = clamp01((x - edge0) / (edge1 - edge0));

        return t * t * (3F - 2F * t);
    }

    private static float easeOutCubic(float t)
    {
        float inv = 1F - clamp01(t);

        return 1F - inv * inv * inv;
    }

    private static float easeInQuad(float t)
    {
        float clamped = clamp01(t);

        return clamped * clamped;
    }

    private static float easeInOutCubic(float t)
    {
        float clamped = clamp01(t);

        if (clamped < 0.5F)
        {
            return 4F * clamped * clamped * clamped;
        }

        float f = -2F * clamped + 2F;

        return 1F - (f * f * f) * 0.5F;
    }

    private static float easeOutBack(float t)
    {
        float clamped = clamp01(t);
        float c1 = 1.70158F;
        float c3 = c1 + 1F;
        float x = clamped - 1F;

        return 1F + c3 * x * x * x + c1 * x * x;
    }

    public record Snapshot(
        float elapsed,
        float masterAlpha,
        float diamondScale,
        float diamondAlpha,
        float flashAlpha,
        float shockwaveScale,
        float shockwaveAlpha,
        float tokenScale,
        float tokenAlpha,
        float tokenTiltDeg,
        float tokenYOffsetFactor,
        float giantScale,
        float giantAlpha,
        float giantSlideT,
        float bannerScaleX,
        float bannerAlpha,
        float bannerLiftPx,
        float raysAlpha,
        float raysAngleDeg,
        float sheenProgress,
        float sparkBurstT,
        float settleT
    )
    {}
}
