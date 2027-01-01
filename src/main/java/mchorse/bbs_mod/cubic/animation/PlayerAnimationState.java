package mchorse.bbs_mod.cubic.animation;

/** Engine-independent snapshot of vanilla player animation inputs. */
public record PlayerAnimationState(String pose, int flags, int useTicks, int flightTicks,
    int deathTicks, float leaningPitch, float swingProgress, float sleepYaw, String useAction, String swingType, int swingDuration)
{
    /** How many ticks a swing takes when nothing changes it. */
    public static final int SWING_DURATION = 6;

    public static final int USING_ITEM = 1;
    public static final int TOUCHING_WATER = 2;
    public static final int RIDING = 4;
    public static final int CREATIVE_FLYING = 8;
    public static final int RIPTIDE = 16;
    public static final int LEFT_HANDED = 32;
    public static final int USING_OFFHAND = 64;
    public static final int SWINGING_OFFHAND = 128;
    public static final int CROSSBOW_HOLD = 256;
    public static final PlayerAnimationState DEFAULT = new PlayerAnimationState("STANDING", 0, 0, 0, 0, 0F, 0F, 0F);

    public static float interpolateSwing(float previous, float current, float transition)
    {
        float difference = current - previous;

        if (difference < 0F)
        {
            difference += 1F;
        }

        return previous + difference * transition;
    }

    public PlayerAnimationState(String pose, int flags, int useTicks, int flightTicks,
        int deathTicks, float leaningPitch, float swingProgress, float sleepYaw, String useAction)
    {
        this(pose, flags, useTicks, flightTicks, deathTicks, leaningPitch, swingProgress, sleepYaw, useAction, "", SWING_DURATION);
    }

    public PlayerAnimationState(String pose, int flags, int useTicks, int flightTicks,
        int deathTicks, float leaningPitch, float swingProgress, float sleepYaw)
    {
        this(pose, flags, useTicks, flightTicks, deathTicks, leaningPitch, swingProgress, sleepYaw, "");
    }

    public boolean has(int flag)
    {
        return (this.flags & flag) != 0;
    }

    public boolean isFlying()
    {
        return this.pose.equals("FALL_FLYING") || this.flightTicks > 0;
    }

    public boolean isSwimming()
    {
        return this.pose.equals("SWIMMING");
    }

    public boolean isSleeping()
    {
        return this.pose.equals("SLEEPING");
    }

    public boolean isDead()
    {
        return this.pose.equals("DYING") || this.deathTicks > 0;
    }
}
