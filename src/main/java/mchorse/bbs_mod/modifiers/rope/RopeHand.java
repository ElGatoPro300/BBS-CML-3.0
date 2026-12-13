package mchorse.bbs_mod.modifiers.rope;

/** The hand that holds a rope, relative to the main arm of the player. */
public enum RopeHand
{
    MAIN, OFF;

    public static RopeHand at(float value)
    {
        return Math.round(value) == OFF.ordinal() ? OFF : MAIN;
    }
}
