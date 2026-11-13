package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/** Camera math and collision, shared by timeline playback and the editor POV mode. */
public final class PovCameraRig
{
    public static void apply(Position position, IEntity entity, float transition, int perspective,
        double offsetX, double offsetY, double offsetZ, float fov)
    {
        double x = Lerps.lerp(entity.getPrevX(), entity.getX(), transition);
        double y = Lerps.lerp(entity.getPrevY(), entity.getY(), transition) + entity.getEyeHeight();
        double z = Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition);
        float yaw = (float) Lerps.lerpYaw(entity.getPrevHeadYaw(), entity.getHeadYaw(), transition);
        float pitch = Lerps.lerp(entity.getPrevPitch(), entity.getPitch(), transition);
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
        position.angle.set(yaw + 180F, pitch, 0F, fov);
    }

    private PovCameraRig()
    {}
}
