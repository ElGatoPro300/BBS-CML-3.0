package mchorse.bbs_mod.modifiers.motion;

/**
 * From how much motion on a modifier acts, so it can be left on for a whole scene.
 *
 * @param by        what it looks at
 * @param minSpeed  the speed it starts at, in blocks per tick
 * @param speedFade how much more speed it needs to be complete; 0 is a switch
 * @param minTurn   the rotation it starts at, in degrees per tick
 * @param turnFade  how much more rotation it needs to be complete; 0 is a switch
 */
public record MotionTolerance(By by, float minSpeed, float speedFade, float minTurn, float turnFade)
{
    public enum By
    {
        /** How fast its fastest corner goes (default). */
        SPEED("speed"),
        /** How fast it turns, whatever its size is. */
        ROTATION("rotation"),
        /** The one that counts the most of the two. */
        EITHER("either");

        public final String id;

        /** @return the option with that id, or {@link #SPEED} when it is unknown */
        public static By fromId(String id)
        {
            for (By by : values())
            {
                if (by.id.equals(id))
                {
                    return by;
                }
            }

            return SPEED;
        }

        By(String id)
        {
            this.id = id;
        }

        public boolean usesSpeed()
        {
            return this != ROTATION;
        }

        public boolean usesTurn()
        {
            return this != SPEED;
        }
    }

    private static float past(float value, float min, float fade)
    {
        float over = value - min;

        if (!(over > 0F))
        {
            return 0F;
        }

        return fade <= 0F ? 1F : smooth(over / fade);
    }

    /** From 0 to 1 with no corner at the ends. */
    static float smooth(float value)
    {
        float x = Math.max(0F, Math.min(1F, value));

        return x * x * (3F - 2F * x);
    }

    /** Whether the rotation has to be measured. */
    public boolean looksAtTurn()
    {
        return this.by.usesTurn();
    }

    /**
     * @param speed blocks per tick
     * @param turn  degrees per tick
     * @return how much that motion counts, 0 to 1
     */
    public float factor(float speed, float turn)
    {
        float bySpeed = this.by.usesSpeed() ? past(speed, this.minSpeed, this.speedFade) : 0F;
        float byTurn = this.by.usesTurn() ? past(turn, this.minTurn, this.turnFade) : 0F;

        return Math.max(bySpeed, byTurn);
    }
}
