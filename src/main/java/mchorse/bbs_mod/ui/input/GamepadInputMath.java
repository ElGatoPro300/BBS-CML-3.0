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
    public static final float LOOK_DEGREES_PER_SEC = 160F;

    private GamepadInputMath()
    {}

    /**
     * Applies a radial deadzone and quadratic response curve to a 2D stick vector.
     * Writes normalized {@code [x, y]} into {@code out} (length >= 2).
     */
    public static void shapeStick(float rawX, float rawY, float deadzone, float[] out)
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
        float curved = scaled * scaled;
        float invMag = 1F / mag;

        out[0] = rawX * invMag * curved;
        out[1] = rawY * invMag * curved;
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
