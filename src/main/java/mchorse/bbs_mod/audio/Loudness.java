package mchorse.bbs_mod.audio;

/** How loud a sound is at each moment, whole and in its bands. In each one of them, the loudest moment is 1. */
public final class Loudness
{
    /** The parts a second is measured in. */
    private static final int LEVELS = 60;
    /** The seconds it takes to follow a sound with all of the smoothing. */
    private static final double SLOWEST = 0.25D;
    /** Where the low band ends and the high one starts, in hertz. */
    private static final double LOW = 250D;
    private static final double HIGH = 4000D;
    /** A band that never has more than this part of the energy of the whole sound is not raised up to 1. */
    private static final double FAINT = 0.01D;

    /** The energy of each part, by band. */
    private final double[][] energies;
    private final double seconds;

    private Loudness(double[][] energies, double seconds)
    {
        this.energies = energies;
        this.seconds = seconds;
    }

    /** @param wave the sound, or null for silence */
    public static Loudness create(Wave wave)
    {
        SoundBand[] bands = SoundBand.values();

        if (wave == null || wave.numChannels <= 0 || wave.sampleRate <= 0)
        {
            return new Loudness(new double[bands.length][0], 0D);
        }

        Wave samples = wave.getBytesPerSample() == 2 ? wave : wave.convertTo16();
        int count = samples.data.length / 2;
        int size = Math.max(1, samples.sampleRate * samples.numChannels / LEVELS);
        double[][] energies = new double[bands.length][(count + size - 1) / size];

        for (int channel = 0; channel < samples.numChannels; channel++)
        {
            Filter low = new Filter(LOW, samples.sampleRate, false);
            Filter overLow = new Filter(LOW, samples.sampleRate, true);
            Filter underHigh = new Filter(HIGH, samples.sampleRate, false);
            Filter high = new Filter(HIGH, samples.sampleRate, true);

            for (int i = channel; i < count; i += samples.numChannels)
            {
                double sample = (short) (samples.data[i * 2] & 0xFF | samples.data[i * 2 + 1] << 8) / 32768D;
                double below = low.next(sample);
                double above = high.next(sample);
                double between = underHigh.next(overLow.next(sample));
                int part = i / size;

                energies[SoundBand.ALL.ordinal()][part] += sample * sample;
                energies[SoundBand.LOW.ordinal()][part] += below * below;
                energies[SoundBand.MID.ordinal()][part] += between * between;
                energies[SoundBand.HIGH.ordinal()][part] += above * above;
            }
        }

        double most = getMost(energies[SoundBand.ALL.ordinal()]);

        for (double[] levels : energies)
        {
            divide(levels, Math.max(getMost(levels), most * FAINT));
        }

        return new Loudness(energies, count / (double) (samples.sampleRate * samples.numChannels));
    }

    private static double getMost(double[] levels)
    {
        double most = 0D;

        for (double level : levels)
        {
            most = Math.max(most, level);
        }

        return most;
    }

    private static void divide(double[] levels, double by)
    {
        for (int i = 0; by > 0D && i < levels.length; i++)
        {
            levels[i] /= by;
        }
    }

    public double getSeconds()
    {
        return this.seconds;
    }

    /**
     * From 0 to 1; silence before the start and after the end.
     *
     * @param smoothing from 0 to 1, how slowly it follows the sound
     */
    public double get(SoundBand band, double seconds, double smoothing)
    {
        double[] levels = this.energies[band.ordinal()];

        if (seconds < 0D || seconds >= this.seconds)
        {
            return 0D;
        }

        int end = Math.min(levels.length, (int) Math.floor(seconds * LEVELS) + 1);
        int start = Math.max(0, end - Math.max(1, (int) Math.round(smoothing * SLOWEST * LEVELS)));
        double energy = 0D;

        for (int i = start; i < end; i++)
        {
            energy += levels[i];
        }

        return end <= start ? 0D : Math.sqrt(energy / (end - start));
    }

    /** What is under, or over, a frequency (a Linkwitz-Riley filter of fourth order: the same step twice). */
    private static final class Filter
    {
        private final double b0;
        private final double b1;
        private final double a1;
        private final double a2;
        /* The last values of both steps: two that came in and two that came out */
        private final double[] last = new double[8];

        private Filter(double frequency, int rate, boolean over)
        {
            /* A sound that is sampled too slowly has nothing up there */
            double angle = 2D * Math.PI * Math.min(frequency, rate * 0.45D) / rate;
            double cos = Math.cos(angle);
            double alpha = Math.sin(angle) / Math.sqrt(2D);
            double a0 = 1D + alpha;

            this.b0 = (over ? 1D + cos : 1D - cos) / 2D / a0;
            this.b1 = (over ? -2D : 2D) * this.b0;
            this.a1 = -2D * cos / a0;
            this.a2 = (1D - alpha) / a0;
        }

        private double next(double x)
        {
            return this.step(this.step(x, 0), 4);
        }

        private double step(double x, int i)
        {
            double y = this.b0 * (x + this.last[i + 1]) + this.b1 * this.last[i] - this.a1 * this.last[i + 2] - this.a2 * this.last[i + 3];

            this.last[i + 1] = this.last[i];
            this.last[i] = x;
            this.last[i + 3] = this.last[i + 2];
            this.last[i + 2] = y;

            return y;
        }
    }
}
