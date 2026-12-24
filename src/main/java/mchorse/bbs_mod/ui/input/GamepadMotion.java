package mchorse.bbs_mod.ui.input;

/**
 * Where the gamepad walks the controlled actor, read by the game once per tick.
 */
public final class GamepadMotion
{
    private float forward;
    private float left;
    private boolean sprinting;

    public void set(float forward, float left, boolean sprinting)
    {
        this.forward = forward;
        this.left = left;
        this.sprinting = sprinting;
    }

    public void clear()
    {
        this.set(0F, 0F, false);
    }

    public boolean isMoving()
    {
        return this.forward != 0F || this.left != 0F;
    }

    /** From -1 (backwards) to 1. */
    public float getForward()
    {
        return this.forward;
    }

    /** From -1 (right) to 1 (left), the way the game has it. */
    public float getLeft()
    {
        return this.left;
    }

    public boolean isSprinting()
    {
        return this.sprinting;
    }
}
