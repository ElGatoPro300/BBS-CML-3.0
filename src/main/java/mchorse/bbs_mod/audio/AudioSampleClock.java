package mchorse.bbs_mod.audio;

/** Converts rendered frames to PCM sample frames without per-frame rounding drift. */
public final class AudioSampleClock
{
    private final int sampleRate;
    private final double frameRate;
    private long frames;
    private long samples;

    public AudioSampleClock(int sampleRate, double frameRate)
    {
        if (sampleRate <= 0 || !Double.isFinite(frameRate) || frameRate <= 0D)
        {
            throw new IllegalArgumentException("Invalid audio clock rate");
        }

        this.sampleRate = sampleRate;
        this.frameRate = frameRate;
    }

    public int nextSamples()
    {
        long target = Math.round(++this.frames * this.sampleRate / this.frameRate);
        int count = Math.toIntExact(target - this.samples);

        this.samples = target;

        return count;
    }
}
