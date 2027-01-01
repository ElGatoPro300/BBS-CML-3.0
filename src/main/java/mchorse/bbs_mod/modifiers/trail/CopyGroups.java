package mchorse.bbs_mod.modifiers.trail;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.function.DoubleFunction;

/**
 * Where the groups of an actor leave its copies: where they had the actor at the moment of each one. A copy that goes with the actor goes with its groups too.
 *
 * @param transform what the groups do at a time, or {@code null} when there are none
 * @param now       the time they are read at for the actor
 * @param moved     how far they move the actor now, in the axes the film is drawn in
 */
public record CopyGroups(DoubleFunction<Matrix4f> transform, float now, Vector3f moved)
{
    /** @param actor where the actor is drawn, without its groups */
    public static CopyGroups of(DoubleFunction<Matrix4f> transform, Matrix4f actor, float now)
    {
        Vector3f moved = transform == null ? new Vector3f() : actor.transformDirection(transform.apply(now).getTranslation(new Vector3f()));

        return new CopyGroups(transform, now, moved);
    }

    /**
     * @param copy where the copy would be without them
     * @param time the time of the film that the copy shows
     */
    public Matrix4f place(Matrix4f copy, CopyInstance instance, float time)
    {
        if (this.transform == null)
        {
            return copy;
        }

        boolean follows = instance.followsPosition();
        Matrix4f placed = new Matrix4f(copy).mul(this.transform.apply(follows && instance.followsRotation() ? this.now : time));

        return follows ? placed.setTranslation(copy.getTranslation(new Vector3f()).add(this.moved)) : placed;
    }
}
