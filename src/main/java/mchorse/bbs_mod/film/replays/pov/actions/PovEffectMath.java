package mchorse.bbs_mod.film.replays.pov.actions;

/** Time-based vanilla presentation math, independent of a player, frame rate or render backend. */
public final class PovEffectMath
{
    public record Totem(float x, float y, float scale, float yaw, float pitch, float roll)
    {}

    public static float portalAlpha(float strength)
    {
        return strength <= 0F ? 0F : strength < 1F ? strength * strength * strength * strength * 0.8F + 0.2F : 1F;
    }

    public static float darkness(float phase, float strength)
    {
        return Math.max(0F, (float) Math.cos(phase * Math.PI * 0.025D) * 0.45F * strength);
    }

    public static float nauseaStretch(float strength)
    {
        float factor = 5F / (strength * strength + 5F) - strength * 0.04F;
        return 1F / (factor * factor);
    }

    public static float nauseaAngle(float phase, boolean nausea)
    {
        return (float) Math.toRadians(phase * (nausea ? 7D : 20D));
    }

    public static float fogDistance(float viewDistance, float strength, boolean blindness)
    {
        return viewDistance + Math.max(0F, Math.min(1F, strength)) * ((blindness ? 5F : 15F) - viewDistance);
    }

    public static Totem totem(float phase, float originX, float originY, int width, int height)
    {
        float progress = Math.max(0F, Math.min(1F, phase / 40F));
        float square = progress * progress;
        float cube = square * progress;
        float angle = (10.25F * cube * square - 24.95F * square * square + 25.5F * cube - 13.8F * square + 4F * progress) * (float) Math.PI;
        float sine = (float) Math.sin(angle);
        float wobble = Math.abs((float) Math.sin(angle * 2F));
        float tilt = 6F * (float) Math.cos(progress * 8F);
        return new Totem(width / 2F + originX * width / 4F * wobble, height / 2F + originY * height / 4F * wobble,
            50F + 175F * sine, 900F * Math.abs(sine), tilt, tilt);
    }

    private PovEffectMath()
    {}
}
