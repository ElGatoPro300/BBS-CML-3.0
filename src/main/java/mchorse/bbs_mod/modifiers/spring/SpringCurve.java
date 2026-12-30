package mchorse.bbs_mod.modifiers.spring;

/**
 * How a damped spring goes after what it hangs from. It keeps no state: how far it still is from where something moved to depends only on how long ago that was, so adding up every past movement, each
 * one with what is left of it, gives the place of the spring at any moment. Zero-UI.
 *
 * @param frequency how fast it swings, in radians per tick
 * @param damping   how much it brakes: 1 does not swing, close to 0 swings for a long time
 * @param window    how far back it looks, in ticks; what is left of a movement ends there without a jump
 */
public record SpringCurve(double frequency, double damping, double window)
{
    /** Swings per second. */
    public static final float MIN_SPEED = 0.1F;
    public static final float MAX_SPEED = 10F;
    public static final float MAX_BOUNCE = 0.95F;
    /** Ticks: how far back a slow spring looks at most. */
    public static final float MAX_WINDOW = 40F;

    private static final double TICKS_PER_SECOND = 20D;
    /** After this many times its slowness nothing can be seen of a movement. */
    private static final double FADED = 6D;
    /** The part of the window from which what is left is brought to nothing. */
    private static final double TAPER = 0.6D;
    /** Pieces a stretch of time is added up in; an even number. */
    private static final int PIECES = 8;

    /**
     * @param speed  swings per second
     * @param bounce 0 only arrives, close to 1 goes past it many times
     */
    public static SpringCurve of(float speed, float bounce)
    {
        double frequency = 2D * Math.PI * Math.max(MIN_SPEED, Math.min(MAX_SPEED, speed)) / TICKS_PER_SECOND;
        double damping = 1D - Math.max(0F, Math.min(MAX_BOUNCE, bounce));

        return new SpringCurve(frequency, damping, Math.min(MAX_WINDOW, FADED / (damping * frequency)));
    }

    /** How much of a movement is still left some ticks after it: 1 right then, under 0 when the spring went past it. */
    public double left(double age)
    {
        if (age <= 0D)
        {
            return 1D;
        }

        if (age >= this.window)
        {
            return 0D;
        }

        double fade = Math.exp(-this.damping * this.frequency * age);
        double root = Math.sqrt(Math.max(0D, 1D - this.damping * this.damping));
        double swing = root * this.frequency;
        /* The limit when it does not swing */
        double side = swing * age < 1.0E-6D ? this.damping * this.frequency * age : this.damping / root * Math.sin(swing * age);

        return fade * (Math.cos(swing * age) + side) * this.taper(age / this.window);
    }

    private double taper(double part)
    {
        if (part <= TAPER)
        {
            return 1D;
        }

        double x = (1D - part) / (1D - TAPER);

        return x * x * (3D - 2D * x);
    }

    /** How much is left of something that moved evenly from one moment to another, both of them so many ticks ago. */
    public double left(double from, double to)
    {
        if (to - from <= 0D)
        {
            return this.left(from);
        }

        double sum = this.left(from) + this.left(to);

        for (int i = 1; i < PIECES; i++)
        {
            sum += this.left(from + (to - from) * i / PIECES) * (i % 2 == 0 ? 2D : 4D);
        }

        return sum / (3D * PIECES);
    }
}
