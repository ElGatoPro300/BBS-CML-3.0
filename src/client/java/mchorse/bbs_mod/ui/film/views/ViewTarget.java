package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.clips.ActorPose;
import mchorse.bbs_mod.camera.clips.misc.TrackerFrame;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.utils.Pair;

import org.joml.Vector3d;

/** What is selected in the film editor, as something a view can look at. */
public record ViewTarget(Vector3d point, float radius)
{
    private static final float SMALL = 0.5F;

    /** The camera of the film, the bone that is edited or the actor; null when nothing is selected. */
    public static ViewTarget find(UIFilmPanel film)
    {
        if (film.getCameraRig().isSelected())
        {
            Point point = film.getCameraRig().getPose().point;

            return new ViewTarget(new Vector3d(point.x, point.y, point.z), SMALL);
        }

        IEntity entity = film.getController().getCurrentEntity();

        if (entity == null)
        {
            return null;
        }

        Pair<String, TransformSpace> bone = film.getController().getBone();

        if (bone != null && bone.a != null)
        {
            TrackerFrame frame = TrackerFrame.resolve(film.getController().getEntities(), ActorPose.live(entity, 0F),
                TrackerFrame::collectBones, bone.a, entity.getX(), entity.getY(), entity.getZ());

            if (frame != null)
            {
                return new ViewTarget(frame.position(new Point(0D, 0D, 0D)), SMALL);
            }
        }

        float height = (float) entity.getPickingHitbox().h;
        float width = (float) entity.getPickingHitbox().w;

        return new ViewTarget(new Vector3d(entity.getX(), entity.getY() + height / 2D, entity.getZ()), Math.max(SMALL, Math.max(width, height) / 2F));
    }
}
