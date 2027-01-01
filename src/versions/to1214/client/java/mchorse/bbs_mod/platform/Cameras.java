package mchorse.bbs_mod.platform;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Where the camera of the game is and how it is turned. */
public final class Cameras
{
    private Cameras()
    {}

    public static Vec3 position(Camera camera)
    {
        return camera.getPosition();
    }

    public static float pitch(Camera camera)
    {
        return camera.getXRot();
    }

    public static float yaw(Camera camera)
    {
        return camera.getYRot();
    }

    public static Vector3f forward(Camera camera)
    {
        return new Vector3f(camera.getLookVector());
    }

    /** How something has to be turned to look at the camera. */
    public static Quaternionf facing()
    {
        return new Quaternionf(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
    }

    /** @param fov the field of view of the options, in degrees */
    public static Camera.NearPlane nearPlane(Camera camera, int fov)
    {
        return camera.getNearPlane();
    }
}
