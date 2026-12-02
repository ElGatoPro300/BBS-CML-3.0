package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.graphics.window.SceneRenderBackend;
import mchorse.bbs_mod.mixin.client.SecondaryCameraAccessor;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;

final class SceneViewCamera extends Camera
{
    void configure(Position pose)
    {
        Minecraft client = Minecraft.getInstance();
        SecondaryCameraAccessor access = (SecondaryCameraAccessor) (Object) this;

        access.bbs$setArea(client.level);
        access.bbs$setEntity(client.player);
        access.bbs$setReady(true);
        this.setPosition(pose.point.x, pose.point.y, pose.point.z);
        /* BBS stores yaw with a 180-degree offset from Minecraft's camera. */
        this.setRotation(pose.angle.yaw - 180F, pose.angle.pitch);
    }

    void configure(Position pose, int width, int height)
    {
        this.configure(pose);
        Minecraft client = Minecraft.getInstance();
        SecondaryCameraAccessor access = (SecondaryCameraAccessor) (Object) this;
        this.rotation().rotateZ((float) Math.toRadians(-pose.angle.roll));
        this.attributeProbe().tick(client.level, this.position());
        float far = Math.max(client.options.getEffectiveRenderDistance() * 64F,
            client.options.cloudRange().get() * 16F);
        access.bbs$setFov(pose.angle.fov);
        access.bbs$setDepthFar(far);
        access.bbs$setupPerspective(0.05F, far, pose.angle.fov, width, height);
        /* FrustumIntersection expects standard OpenGL NDC, not the reverse-Z render projection. */
        Matrix4f cullProjection = new Matrix4f().perspective((float) Math.toRadians(pose.angle.fov), (float) width / (float) height, 0.05F, far);
        access.bbs$prepareCullFrustum(SceneRenderBackend.cameraView(this, 0F), cullProjection, this.position());
    }
}
