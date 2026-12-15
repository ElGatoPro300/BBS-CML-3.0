package mchorse.bbs_mod.modifiers.rope;

/** What a rope goes to: a replay of the film, or a point. */
public enum RopeDestination
{
    ENTITY, POINT;

    public static RopeDestination at(float value)
    {
        return Math.round(value) == POINT.ordinal() ? POINT : ENTITY;
    }
}
