package mchorse.bbs_mod.modifiers.constraint;

import org.joml.Quaternionf;

/**
 * What the form of a target says about it, besides where it is.
 *
 * @param front what takes back the turn a bone has at rest: two bones that are at rest are turned the same, whatever axes their rigs have
 * @param local what it is by itself: a body part from the bone it is on, and a bone from its rest. It is {@code null} when that is not known here
 */
public record ConstraintReading(Quaternionf front, ConstraintFrame local)
{
    public static ConstraintReading plain()
    {
        return new ConstraintReading(new Quaternionf(), null);
    }
}
