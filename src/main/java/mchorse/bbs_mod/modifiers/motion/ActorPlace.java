package mchorse.bbs_mod.modifiers.motion;

import org.joml.Matrix4f;
import org.joml.Vector3d;

/**
 * Where an actor was drawn at one moment. It is read and never changed. Zero-UI.
 *
 * @param position its place in the world
 * @param matrix   the way it faces, around that place
 */
public record ActorPlace(Vector3d position, Matrix4f matrix)
{
    /** At the origin of the world: what does not move by itself, or where nobody can see that it does. */
    public static final ActorPlace REST = new ActorPlace(new Vector3d(), new Matrix4f());

    static double turned(ActorPlace a, ActorPlace b)
    {
        return MotionBlend.turned(a.matrix, b.matrix);
    }

    /** @return how far apart they are, in blocks */
    static double moved(ActorPlace a, ActorPlace b)
    {
        return a.position.distance(b.position);
    }

    static ActorPlace blend(ActorPlace a, ActorPlace b, double t)
    {
        return new ActorPlace(new Vector3d(a.position).lerp(b.position, t), MotionBlend.between(a.matrix, b.matrix, (float) t));
    }
}
