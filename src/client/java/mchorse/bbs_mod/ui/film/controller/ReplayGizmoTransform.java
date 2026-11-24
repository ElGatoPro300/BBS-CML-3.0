package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayTransformEdit;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3d;

/**
 * Adapts the existing transform gesture to a replay's current frame.
 * Not mounted in the film panel tree — {@link #getContext()} comes from the
 * picking host so trackball promote-during-render cannot mutate panel children.
 */
final class ReplayGizmoTransform extends UIPropTransform
{
    private final FilmPickingController.Host host;
    private final ReplayTransformEdit edit;

    ReplayGizmoTransform(FilmPickingController.Host host)
    {
        /* Gesture input needs the editor context, but this adapter is not a panel child. */
        this.host = host;

        Replay replay = host.panel().replayEditor.getReplay();

        this.edit = new ReplayTransformEdit(replay.keyframes, replay.getTick(host.panel().getCursor()));
        Transform transform = new Transform();

        transform.rotate.set((float) Math.toRadians(this.edit.initial("pitch")),
            (float) Math.toRadians(-this.edit.initial("bodyYaw")), 0F);
        float pitch = transform.rotate.x;
        float yaw = transform.rotate.y;

        this.setTransform(transform);
        Vector3d origin = new Vector3d(replay.keyframes.x.interpolate(0F), replay.keyframes.y.interpolate(0F), replay.keyframes.z.interpolate(0F));
        Vector3d offset = new Vector3d(replay.relativeOffset.get().x, replay.relativeOffset.get().y, replay.relativeOffset.get().z);

        this.callbacks(null, () ->
        {
            this.edit.apply(transform.translate.x, transform.translate.y, transform.translate.z,
                rotationDelta(transform.rotate.x - pitch),
                -rotationDelta(transform.rotate.y - yaw));
            if (replay.isCameraRelative())
            {
                Vector3d adjusted = new Vector3d(offset).add(origin).sub(
                    replay.keyframes.x.interpolate(0F), replay.keyframes.y.interpolate(0F), replay.keyframes.z.interpolate(0F));

                if (adjusted.x != replay.relativeOffset.get().x || adjusted.y != replay.relativeOffset.get().y || adjusted.z != replay.relativeOffset.get().z)
                {
                    replay.relativeOffset.preNotify();
                    replay.relativeOffset.set(new Point(adjusted.x, adjusted.y, adjusted.z));
                    replay.relativeOffset.postNotify();
                }
            }
        }, () -> replay.keyframes.preNotify(IValueListener.FLAG_UNMERGEABLE));

    }

    private static double rotationDelta(float radians)
    {
        double degrees = Math.toDegrees(radians);

        return Math.abs(degrees) < 1E-4D ? 0D : degrees;
    }

    @Override
    public UIContext getContext()
    {
        UIContext context = this.host.uiContext();

        return context != null ? context : super.getContext();
    }

    @Override
    public TransformSpace pickedSpace()
    {
        return TransformSpace.GLOBAL;
    }

    @Override
    public boolean isRotationChannelOnly()
    {
        return true;
    }
}
