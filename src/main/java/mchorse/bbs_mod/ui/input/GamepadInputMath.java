package mchorse.bbs_mod.ui.input;

/**
 * Pure domain math for gamepad analog sticks (radial deadzone and non-linear response curve).
 * Zero Minecraft or GLFW dependencies.
 */
public final class GamepadInputMath
{
    public static final float STICK_DEADZONE = 0.16F;
    public static final float CURSOR_SPEED_PX_PER_SEC = 520F;
    public static final float SCROLL_SPEED_PER_SEC = 14F;
    /** Pointing takes a clear push, not the way back to the center. */
    private static final float SECTOR_DEADZONE = 0.5F;
    public static final float LOOK_DEGREES_PER_SEC = 160F;

    private GamepadInputMath()
    {}

    /**
     * Applies a radial deadzone and quadratic response curve to a 2D stick vector.
     * Writes normalized {@code [x, y]} into {@code out} (length >= 2).
     */
    public static void shapeStick(float rawX, float rawY, float deadzone, float[] out)
    {
        applyDeadzone(rawX, rawY, deadzone, out);

        float magnitude = (float) Math.sqrt(out[0] * out[0] + out[1] * out[1]);

        out[0] *= magnitude;
        out[1] *= magnitude;
    }

    /** Same as {@link #shapeStick} with no curve, for when the position of the stick itself matters. */
    public static void applyDeadzone(float rawX, float rawY, float deadzone, float[] out)
    {
        float mag = (float) Math.sqrt(rawX * rawX + rawY * rawY);

        if (mag <= deadzone || mag <= 1e-6F)
        {
            out[0] = 0F;
            out[1] = 0F;

            return;
        }

        float clamped = Math.min(1F, mag);
        float scaled = (clamped - deadzone) / (1F - deadzone);
        float invMag = 1F / mag;

        out[0] = rawX * invMag * scaled;
        out[1] = rawY * invMag * scaled;
    }

    /**
     * @param count how many sectors the circle has, the first one centered at the top and the rest clockwise
     * @return the sector the stick points at, or -1 while it is close to its center
     */
    public static int getSector(float x, float y, int count)
    {
        if (x * x + y * y < SECTOR_DEADZONE * SECTOR_DEADZONE)
        {
            return -1;
        }

        double turn = Math.atan2(x, -y) / (Math.PI * 2D);

        return Math.floorMod((int) Math.round(turn * count), count);
    }

    public static float clampCoord(float value, int maxExclusive)
    {
        if (maxExclusive <= 1)
        {
            return 0F;
        }

        return Math.max(0F, Math.min(maxExclusive - 1F, value));
    }
}
