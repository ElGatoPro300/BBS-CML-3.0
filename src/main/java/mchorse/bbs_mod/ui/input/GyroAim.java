package mchorse.bbs_mod.ui.input;

/**
 * Turns what the gyroscope of a gamepad measures into degrees to look.
 *
 * <p>A gyroscope that rests doesn't measure exactly zero, which would turn the camera on its own. So
 * every time it rests for a while, what it measures is taken as its zero.</p>
 */
public final class GyroAim
{
    /** Seconds without moving to take what is measured as zero. */
    private static final float REST_SECONDS = 1F;
    /** How much the measures of a gamepad that rests differ, in radians per second. */
    private static final float REST_RANGE = 0.02F;
    /** The most a gyroscope is off, in radians per second: a steady turn faster than this isn't a rest. */
    private static final float MAX_BIAS = 0.05F;
    /** Below this speed, in radians per second, it is the trembling of the hands. */
    private static final float TREMBLE = 0.02F;

    private final float[] min = new float[2];
    private final float[] max = new float[2];
    private final float[] sum = new float[2];
    private final float[] bias = new float[2];
    private final float[] look = new float[2];
    private int samples;
    private float seconds;

    /**
     * @param pitch radians per second, positive when the front of the gamepad goes up
     * @param yaw radians per second, positive to the left
     * @param delta seconds since the last measure
     */
    public void update(float pitch, float yaw, float delta)
    {
        this.calibrate(pitch, yaw, delta);

        float x = pitch - this.bias[0];
        float y = yaw - this.bias[1];
        float speed = (float) Math.sqrt(x * x + y * y);
        float degrees = (float) Math.toDegrees(delta) * Math.min(1F, speed / TREMBLE);

        this.look[0] = -y * degrees;
        this.look[1] = -x * degrees;
    }

    /** Forgets its zero, as it belongs to the gamepad. */
    public void reset()
    {
        this.restart();
        this.bias[0] = this.bias[1] = 0F;
        this.look[0] = this.look[1] = 0F;
    }

    /** Degrees of the last measure, positive to the right. */
    public float getYaw()
    {
        return this.look[0];
    }

    /** Degrees of the last measure, positive down. */
    public float getPitch()
    {
        return this.look[1];
    }

    private void calibrate(float pitch, float yaw, float delta)
    {
        this.sample(0, pitch);
        this.sample(1, yaw);
        this.samples += 1;
        this.seconds += delta;

        if (this.max[0] - this.min[0] > REST_RANGE || this.max[1] - this.min[1] > REST_RANGE)
        {
            this.restart();
        }
        else if (this.seconds >= REST_SECONDS)
        {
            float x = this.sum[0] / this.samples;
            float y = this.sum[1] / this.samples;

            if (Math.abs(x) <= MAX_BIAS && Math.abs(y) <= MAX_BIAS)
            {
                this.bias[0] = x;
                this.bias[1] = y;
            }

            this.restart();
        }
    }

    private void sample(int axis, float value)
    {
        this.min[axis] = this.samples == 0 ? value : Math.min(this.min[axis], value);
        this.max[axis] = this.samples == 0 ? value : Math.max(this.max[axis], value);
        this.sum[axis] = this.samples == 0 ? value : this.sum[axis] + value;
    }

    private void restart()
    {
        this.samples = 0;
        this.seconds = 0F;
    }
}
