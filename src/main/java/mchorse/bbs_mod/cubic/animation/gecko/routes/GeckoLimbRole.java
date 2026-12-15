package mchorse.bbs_mod.cubic.animation.gecko.routes;

/** What a bone does in the body, read from its name. */
public enum GeckoLimbRole
{
    HEAD,
    RIGHT_ARM,
    LEFT_ARM,
    RIGHT_LEG,
    LEFT_LEG,
    TORSO,
    OTHER;

    public static GeckoLimbRole resolve(String limbId)
    {
        String key = limbId == null ? "" : limbId.toLowerCase();

        if (key.contains("head") || key.equals("helmet"))
        {
            return HEAD;
        }

        if (key.equals("right_arm") || key.equals("arm_right") || key.contains("rarm") || key.contains("rightarm"))
        {
            return RIGHT_ARM;
        }

        if (key.equals("left_arm") || key.equals("arm_left") || key.contains("larm") || key.contains("leftarm"))
        {
            return LEFT_ARM;
        }

        if (key.equals("right_leg") || key.equals("leg_right") || key.contains("rleg") || key.contains("rightleg"))
        {
            return RIGHT_LEG;
        }

        if (key.equals("left_leg") || key.equals("leg_left") || key.contains("lleg") || key.contains("leftleg"))
        {
            return LEFT_LEG;
        }

        if (key.equals("torso") || key.equals("body") || key.equals("chest"))
        {
            return TORSO;
        }

        return OTHER;
    }

    public boolean isArm()
    {
        return this == RIGHT_ARM || this == LEFT_ARM;
    }

    public boolean isLimb()
    {
        return this.isArm() || this == RIGHT_LEG || this == LEFT_LEG;
    }

    public boolean isLeft()
    {
        return this == LEFT_ARM || this == LEFT_LEG;
    }
}
