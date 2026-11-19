package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.replays.pov.PovHurtSample;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/** Shared scoped matrix operation for recorded and live hurt-camera inputs. */
public final class PovCameraShake
{
    public static void apply(PoseStack matrices, PovHurtSample sample, float strength)
    {
        matrices.mulPose(Axis.ZP.rotationDegrees(sample.deathRoll()));
        matrices.mulPose(Axis.YP.rotationDegrees(-sample.damageYaw()));
        matrices.mulPose(Axis.ZP.rotationDegrees(sample.hurtRoll(strength)));
        matrices.mulPose(Axis.YP.rotationDegrees(sample.damageYaw()));
    }

    public static void apply(PoseStack matrices, PovPlaybackFrame frame, float strength)
    {
        if (frame.replay().pov.cameraShake.get() && (frame.clip() == null || frame.clip().cameraShake.get()))
        {
            apply(matrices, frame.replay().pov.camera.sample(frame.tick()), strength);
        }
    }

    private PovCameraShake()
    {}
}
