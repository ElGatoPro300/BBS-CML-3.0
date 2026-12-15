package mchorse.bbs_mod.modifiers.rope;

/**
 * Where an end of a rope is on a form. {@link #AUTO} picks by the form: the hand of a model that
 * declares one, else the point of the game.
 */
public enum RopeAnchor
{
    AUTO, VANILLA, HAND, BONES;

    public static RopeAnchor at(float value)
    {
        return values()[Math.max(0, Math.min(values().length - 1, Math.round(value)))];
    }
}
