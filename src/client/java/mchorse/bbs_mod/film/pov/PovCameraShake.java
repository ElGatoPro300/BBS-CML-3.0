package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.replays.pov.PovHurtSample;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

/** Shared scoped matrix operation for recorded and live hurt-camera inputs. */
public final class PovCameraShake
{
    public static void apply(MatrixStack matrices, PovHurtSample sample, float strength)
    {
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sample.deathRoll()));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-sample.damageYaw()));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(sample.hurtRoll(strength)));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sample.damageYaw()));
    }

    public static void apply(MatrixStack matrices, PovPlaybackFrame frame, float strength)
    {
        if (frame.replay().pov.cameraShake.get() && (frame.clip() == null || frame.clip().cameraShake.get()))
        {
            apply(matrices, frame.replay().pov.camera.sample(frame.tick()), strength);
        }
    }

    private PovCameraShake()
    {}
}
