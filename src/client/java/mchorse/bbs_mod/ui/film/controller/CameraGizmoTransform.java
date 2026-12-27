package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.camera.CameraOrientation;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformOp;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Moves the camera of the film with the gizmo. The transform is what the drag did to the camera since it
 * started, in the axes of the world, so it starts empty whatever the angles of the camera are.
 */
final class CameraGizmoTransform extends UIPropTransform
{
    private static final float STILL = 1.0E-12F;

    private final FilmPickingController.Host host;
    private final FilmCameraRig rig;
    private final Clip clip;
    private final BaseType original;
    private final Position start;
    private final Position pose;
    private boolean written;

    CameraGizmoTransform(FilmPickingController.Host host, FilmCameraRig rig, Clip clip)
    {
        this.host = host;
        this.rig = rig;
        this.clip = clip;
        this.original = clip.toData();
        this.start = rig.evaluatePose();
        this.pose = this.start.copy();

        Transform transform = new Transform();

        transform.rotationMode = Transform.RotationMode.QUATERNION;
        rig.separateUndo();
        this.setTransform(transform);
        this.callbacks(null, this::apply, rig::separateUndo);
    }

    Position getStart()
    {
        return this.start;
    }

    private void apply()
    {
        Transform transform = this.getTransform();
        Vector3f move = transform.translate;
        boolean turned = new Vector3f(transform.quat.x, transform.quat.y, transform.quat.z).lengthSquared() > STILL;

        if (!turned && move.lengthSquared() <= STILL)
        {
            /* A click or a rejected drag must not leave keyframes behind */
            if (this.written)
            {
                this.written = false;
                BaseValue.edit(this.clip, (clip) -> clip.fromData(this.original));
                this.rig.select(this.clip);
            }

            return;
        }

        this.pose.point.set(this.start.point.x + move.x, this.start.point.y + move.y, this.start.point.z + move.z);

        if (!turned)
        {
            this.pose.angle.set(this.start.angle);
        }
        else if (this.getGesture().getOp() == TransformOp.ROTATE && this.getGesture().getAxis() == Axis.Y)
        {
            CameraOrientation.pan(this.pose.angle, this.start.angle, transform.quat);
        }
        else
        {
            CameraOrientation.follow(this.pose.angle, transform.quat.mul(CameraOrientation.rotation(this.start.angle), new Quaternionf()));
        }

        this.written = true;
        this.rig.write(this.clip, this.pose);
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
        return TransformSpace.LOCAL;
    }
}
