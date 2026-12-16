package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.film.capture.nbt.PoseStart;

import net.minecraft.nbt.NbtCompound;

/**
 * Keeps the time of the last change of pose of a mob form in step with the film (see {@link PoseStart}): the NBT the
 * entity reads says the world time that is as long ago as the change is in the film.
 */
public final class MobPoseClock
{
    /** The world time the entity was last told the pose started at; 0 before it was told any. */
    private long told;

    public void reset()
    {
        this.told = 0L;
    }

    /**
     * Whether the entity has to read the time again: the film moved apart from the world (a pause, a jump).
     *
     * @param elapsed the ticks since the change in the film, or a negative number when no track says it
     */
    public boolean drifted(long elapsed, long worldTime)
    {
        if (elapsed < 0L)
        {
            return false;
        }

        if (this.told == 0L)
        {
            return true;
        }

        long age = worldTime - this.told;

        return elapsed >= PoseStart.SETTLED ? age < PoseStart.SETTLED : Math.abs(age - elapsed) > 1L;
    }

    public void apply(NbtCompound compound, long elapsed, long worldTime)
    {
        if (elapsed < 0L || !compound.contains(PoseStart.KEY))
        {
            return;
        }

        this.told = Math.max(1L, worldTime - elapsed);
        compound.putLong(PoseStart.KEY, compound.getLong(PoseStart.KEY) < 0L ? -this.told : this.told);
    }
}
