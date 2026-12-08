package mchorse.bbs_mod.film.capture;

/**
 * Decides which sounds of a captured entity go into the film: all of them but the footsteps.
 * The id is the one of the sound event (for example {@code entity.cow.ambient}); a step is any
 * id with a {@code step} part in its path ({@code entity.zombie.step}, {@code block.grass.step},
 * {@code entity.horse.step_wood}), which also covers the steps of modded entities.
 */
public final class MobSoundFilter
{
    private MobSoundFilter()
    {}

    public static boolean shouldRecord(String soundId)
    {
        return soundId != null && !soundId.isEmpty() && !isFootstep(soundId);
    }

    public static boolean isFootstep(String soundId)
    {
        String path = soundId.indexOf(':') >= 0 ? soundId.substring(soundId.indexOf(':') + 1) : soundId;

        for (String part : path.split("[.]"))
        {
            if (part.equals("step") || part.startsWith("step_"))
            {
                return true;
            }
        }

        return false;
    }
}
