package mchorse.bbs_mod.film.replays.pov;

/** Engine-independent hurt/death camera angles in degrees. */
public record PovHurtSample(float hurtTime, int maxHurtTime, float damageYaw, float deathTime)
{
    public float hurtRoll(float strength)
    {
        float phase = Math.max(0F, Math.min(1F, this.hurtTime / Math.max(1, this.maxHurtTime)));
        return (float) (-Math.sin(phase * phase * phase * phase * Math.PI) * 14D * strength);
    }

    public float deathRoll()
    {
        return this.deathTime <= 0F ? 0F : 40F - 8000F / (Math.min(this.deathTime, 20F) + 200F);
    }
}
