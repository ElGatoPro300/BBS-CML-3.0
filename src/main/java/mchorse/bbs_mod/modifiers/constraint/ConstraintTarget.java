package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.forms.PathForm;

import org.joml.Matrix4f;

/**
 * Where the target of a constraint is, from what the form of the constraint hangs from.
 *
 * @param place {@code null} when it cannot be followed
 * @param path  the target when it is a path, or {@code null}
 * @param reading what its form says about it, for a constraint that asks for it; {@code null} for the others
 */
public record ConstraintTarget(Status status, Matrix4f place, PathForm path, ConstraintReading reading)
{
    public enum Status
    {
        FOUND,
        /** Its replay is not in the film. */
        MISSING,
        /** There is no path there. */
        NO_PATH,
        /** The bone or the body part is not there. */
        NO_MEMBER,
        /** It goes wherever the constraint takes what it is on. */
        CYCLE,
        /** One of the two is in the image of a framebuffer. */
        IMAGE,
        /** The form has bones of another kind, which cannot be moved. */
        BONE,
        /** It is for bones, and it is on the form itself. */
        WHOLE,
        /** An IK chain or the physics move the same bones. */
        TAKEN
    }

    public static ConstraintTarget found(Matrix4f place, PathForm path)
    {
        return found(place, path, null);
    }

    public static ConstraintTarget found(Matrix4f place, PathForm path, ConstraintReading reading)
    {
        return place.isFinite() ? new ConstraintTarget(Status.FOUND, place, path, reading) : failure(Status.CYCLE);
    }

    public static ConstraintTarget failure(Status status)
    {
        return new ConstraintTarget(status, null, null, null);
    }
}
