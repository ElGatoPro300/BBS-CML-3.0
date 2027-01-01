package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import io.netty.util.collection.IntObjectMap;

/** Camera math and collision, shared by timeline playback and the editor POV mode. */
public final class PovCameraRig
{
    public static void apply(Position position, PovPlaybackFrame frame, IntObjectMap<IEntity> entities,
        float transition, int perspective, double offsetX, double offsetY, double offsetZ, float fov)
    {
        eye(position, frame.entity(), transition, fov);
        boolean head = frame.clip() == null ? frame.replay().pov.hardcoreLook.get() : frame.clip().hardcoreLook.get();
        if (!head || !PovHeadCamera.apply(position, frame.entity(), entities, transition))
        {
            applyHold(position, frame.entity(), entities, transition);
        }
        finish(position, perspective, offsetX, offsetY, offsetZ);
    }

    /** Puts the eyes where the anchor, the links and the constraints of an actor take it. The view does not turn with the anchor, which leaves it to the head. */
    private static void applyHold(Position position, IEntity entity, IntObjectMap<IEntity> entities, float transition)
    {
        Form form = entity == null ? null : entity.getForm();
        ActorHold hold = form == null ? null : form.getHold();

        if (hold == null || entities == null || (!AnchorResolver.isActive(hold.anchor()) && !hold.turns()))
        {
            return;
        }

        double x = Lerps.lerp(entity.getPrevX(), entity.getX(), transition);
        double y = Lerps.lerp(entity.getPrevY(), entity.getY(), transition);
        double z = Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition);
        Matrix4f still = BaseFilmController.getMatrixForRenderWithRotation(entity, x, y, z, transition);
        Matrix4f held = BaseFilmController.getTotalMatrix(entities, hold, still, x, y, z, transition, 0).a;

        if (held == null)
        {
            return;
        }

        Vector3d eyes = new Matrix4d(held).transformPosition(new Vector3d(0D, entity.getEyeHeight(), 0D));

        position.point.set(x + eyes.x, y + eyes.y, z + eyes.z);

        if (hold.turns())
        {
            Matrix4f anchored = BaseFilmController.getTotalMatrix(entities, hold.with(hold.anchor()), still, x, y, z, transition, 0).a;

            turn(position, anchored == null ? still : anchored, held);
        }
    }

    /** Turns the view as much as one matrix is turned from another. */
    private static void turn(Position position, Matrix4f from, Matrix4f to)
    {
        Quaternionf view = new Quaternionf().rotationYXZ(MathUtils.toRad(180F - position.angle.yaw), MathUtils.toRad(position.angle.pitch), 0F);
        Quaternionf change = to.getUnnormalizedRotation(new Quaternionf()).mul(from.getUnnormalizedRotation(new Quaternionf()).conjugate());
        Vector3f angles = change.mul(view).getEulerAnglesYXZ(new Vector3f());

        position.angle.yaw = 180F - MathUtils.toDeg(angles.y);
        position.angle.pitch = MathUtils.toDeg(angles.x);
        position.angle.roll = MathUtils.toDeg(angles.z);
    }

    /**
     * The view from the eyes of an actor that has no first person of its own.
     *
     * @param entities the actors it can be held by, or null to leave it where its movement puts it
     */
    public static void apply(Position position, IEntity entity, IntObjectMap<IEntity> entities, float transition, float fov)
    {
        eye(position, entity, transition, fov);
        applyHold(position, entity, entities, transition);
    }

    private static void eye(Position position, IEntity entity, float transition, float fov)
    {
        position.point.set(Lerps.lerp(entity.getPrevX(), entity.getX(), transition),
            Lerps.lerp(entity.getPrevY(), entity.getY(), transition) + entity.getEyeHeight(),
            Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition));
        float yaw = (float) Lerps.lerpYaw(entity.getPrevHeadYaw(), entity.getHeadYaw(), transition);
        float pitch = Lerps.lerp(entity.getPrevPitch(), entity.getPitch(), transition);
        position.angle.set(yaw + 180F, pitch, 0F, fov);
    }

    private static void finish(Position position, int perspective, double offsetX, double offsetY, double offsetZ)
    {
        double x = position.point.x;
        double y = position.point.y;
        double z = position.point.z;
        float yaw = position.angle.yaw - 180F;
        float pitch = position.angle.pitch;
        double radians = Math.toRadians(yaw);

        x += offsetX * Math.cos(radians) - offsetZ * Math.sin(radians);
        y += offsetY;
        z += offsetX * Math.sin(radians) + offsetZ * Math.cos(radians);

        if (perspective != 0)
        {
            double direction = perspective == 1 ? 1D : -1D;
            Vec3d start = new Vec3d(x, y, z);
            Vec3d end = start.add(Math.sin(radians) * Math.cos(Math.toRadians(pitch)) * 4D * direction,
                Math.sin(Math.toRadians(pitch)) * 4D * direction,
                -Math.cos(radians) * Math.cos(Math.toRadians(pitch)) * 4D * direction);
            MinecraftClient client = MinecraftClient.getInstance();

            if (client.world != null && client.player != null)
            {
                HitResult hit = client.world.raycast(new RaycastContext(start, end,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, client.player));

                if (hit.getType() == HitResult.Type.BLOCK)
                {
                    double length = start.distanceTo(end);
                    end = start.lerp(end, Math.max(0D, (start.distanceTo(hit.getPos()) - 0.1D) / length));
                }
            }

            x = end.x;
            y = end.y;
            z = end.z;

            if (perspective == 2)
            {
                yaw += 180F;
                pitch = -pitch;
            }
        }

        position.point.set(x, y, z);
        position.angle.yaw = yaw + 180F;
        position.angle.pitch = pitch;
    }

    private PovCameraRig()
    {}
}
