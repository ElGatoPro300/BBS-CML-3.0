package mchorse.bbs_mod.audio;

/** Which part of a sound is listened to. */
public enum SoundBand
{
    ALL("sound"), LOW("sound.low"), MID("sound.mid"), HIGH("sound.high");

    /** How a formula names it. */
    public final String variable;

    private SoundBand(String variable)
    {
        this.variable = variable;
    }

    /** The band a formula names, or null when it is something else. */
    public static SoundBand of(String variable)
    {
        for (SoundBand band : values())
        {
            if (band.variable.equals(variable))
            {
                return band;
            }
        }

        return null;
    }

    public static SoundBand get(int index)
    {
        return index < 0 || index >= values().length ? ALL : values()[index];
    }
}
