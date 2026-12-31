package mchorse.bbs_mod.text.style;

/**
 * How far the animations of a text are, all from 0 to 1.
 *
 * @param in how much of it has appeared, {@code out} how much has gone and {@code spoken} how much was said
 */
public record TextTime(float in, float out, float spoken)
{
    /** A text without a time of its own: its properties say how far it is. */
    public static TextTime of(TextStyle style)
    {
        return new TextTime(style.get(TextStyleFields.IN_PROGRESS), style.get(TextStyleFields.OUT_PROGRESS), style.get(TextStyleFields.KARAOKE_PROGRESS));
    }

    /** A text that is there for some ticks. */
    public static TextTime of(TextStyle style, float tick, float duration)
    {
        float in = style.get(TextStyleFields.IN_TIME);
        float out = style.get(TextStyleFields.OUT_TIME);
        boolean manual = style.get(TextStyleFields.KARAOKE_MANUAL);

        return new TextTime(
            in <= 0F ? 1F : clamp(tick / in),
            out <= 0F ? 0F : clamp((tick - duration + out) / out),
            manual ? style.get(TextStyleFields.KARAOKE_PROGRESS) : clamp(tick / Math.max(1F, duration))
        );
    }

    static float clamp(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }
}
