package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter.EmissionTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

/** One birth's source-local placement, shared by live and reconstructed native particles. */
final class PovParticleEmissionTransform
{
    static EmissionTransform sample(PovParticleClip clip, Replay replay, IEntity actor, float sourceTick)
    {
        Transform transform = clip.transform.interpolate(sourceTick, new Transform());
        Matrix4f matrix = transform.createMatrix();
        Matrix3f rotation = transform.createRotationMatrix();
        Vector3d origin = new Vector3d(matrix.getTranslation(new Vector3f()));
        Vector3f velocity = new Vector3f(clip.velocity.interpolate(sourceTick, new Vector3f()));
        matrix.transformDirection(velocity);
        Vector3f spread = new Vector3f(clip.spread.interpolate(sourceTick, new Vector3f()));
        spread.mul(Math.abs(transform.scale.x), Math.abs(transform.scale.y), Math.abs(transform.scale.z));
        float scale = Math.max(0F, clip.size.interpolate(sourceTick, 1F))
            * (Math.abs(transform.scale.x) + Math.abs(transform.scale.y) + Math.abs(transform.scale.z)) / 3F;
        if (clip.space.get().equals("actor") && actor != null)
        {
            float birth = sourceTick + clip.tick.get() - clip.sourceOffset.get();
            float yaw = (float) Math.toRadians(replay.keyframes.yaw.interpolate(birth, (double) actor.getYaw()));
            Vector3f offset = new Vector3f((float) origin.x, (float) origin.y, (float) origin.z).rotateY(-yaw);
            origin.set(offset).add(replay.keyframes.x.interpolate(birth, actor.getX()), replay.keyframes.y.interpolate(birth, actor.getY()),
                replay.keyframes.z.interpolate(birth, actor.getZ()));
            velocity.rotateY(-yaw);
            rotation = new Matrix3f().rotationY(-yaw).mul(rotation);
        }
        else if (clip.space.get().equals("view"))
        {
            origin.z -= 1D;
        }
        return new EmissionTransform(origin, rotation, velocity, spread, scale);
    }

    private PovParticleEmissionTransform()
    {}
}
