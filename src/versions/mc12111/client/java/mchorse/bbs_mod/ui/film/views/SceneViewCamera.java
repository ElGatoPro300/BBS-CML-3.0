package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.mixin.client.SecondaryCameraAccessor;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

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

    void configureForRender(Position pose)
    {
        this.configure(pose);
        this.rotation().rotateZ((float) Math.toRadians(-pose.angle.roll));
        this.attributeProbe().tick(Minecraft.getInstance().level, this.position());
    }
}
