package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.mixin.client.SecondaryCameraAccessor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;

final class SceneViewCamera extends Camera
{
    void configure(Position pose)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        SecondaryCameraAccessor access = (SecondaryCameraAccessor) (Object) this;

        access.bbs$setArea(client.world);
        access.bbs$setEntity(client.player);
        access.bbs$setReady(true);
        this.setPos(pose.point.x, pose.point.y, pose.point.z);
        /* BBS stores yaw with a 180-degree offset from Minecraft's camera. */
        this.setRotation(pose.angle.yaw - 180F, pose.angle.pitch);
    }

    void configureForRender(Position pose)
    {
        this.configure(pose);
        this.getRotation().rotateZ((float) Math.toRadians(-pose.angle.roll));
        this.getEnvironmentAttributeInterpolator().update(MinecraftClient.getInstance().world, this.getCameraPos());
    }
}
