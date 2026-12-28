package mchorse.bbs_mod.modifiers.motion;

import org.joml.Matrix4f;
import org.joml.Vector3d;

import java.util.Map;

/**
 * Where a form and its bones were at one moment, as they were drawn. Its place in the world is the position, then the actor, the carrier, its own
 * place, and then the bone. It is read and never changed. Zero-UI.
 *
 * @param age      how long ago it was, in ticks; 0 is the moment being drawn
 * @param position where the actor was in the world
 * @param actor    from the root of the form of the actor to the world, around that position: the way it faces, and the transform of that form
 * @param carrier  from what a body part hangs from to the root of the form of the actor. The identity for the form of the actor itself
 * @param own      from the root of the form to what it hangs from: the transforms of the body part. The identity for the form of the actor too
 * @param bones    from each bone to the root of the form
 */
public record MotionSample(float age, Vector3d position, Matrix4f actor, Matrix4f carrier, Matrix4f own, Map<String, Matrix4f> bones)
{
    /** A form at rest at the origin of the world. */
    public static final MotionSample REST = new MotionSample(0F, new Vector3d(), new Matrix4f(), new Matrix4f(), new Matrix4f(), Map.of());
}
