package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.camera.TrackerTransforms;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.utils.MatrixUtils;

import org.joml.Matrix3d;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;

import io.netty.util.collection.IntObjectMap;

import java.util.Locale;

/** Samples the posed head, including native form and anchor transforms, without retaining matrices. */
public final class PovHeadCamera
{
    public static boolean apply(Position position, IEntity entity, IntObjectMap<IEntity> entities, float transition)
    {
        Form form = entity.getForm();
        FormRenderer<?> renderer = form == null ? null : FormUtilsClient.getRenderer(form);

        if (renderer == null)
        {
            return false;
        }
        String configured = "head";
        if (renderer instanceof ModelFormRenderer model)
        {
            model.ensureAnimator(transition);
            if (model.getModel() != null)
            {
                configured = model.getModel().getHeadBone();
            }
        }

        MatrixCache bones = renderer.collectMatrices(entity, transition);
        String head = bones.has(configured) ? configured : bones.keySet().stream()
            .filter(name -> name.equalsIgnoreCase("head") || name.toLowerCase(Locale.ROOT).matches(".*[/._]head"))
            .sorted().findFirst().orElse(null);

        if (head == null)
        {
            return false;
        }

        /* Keep world coordinates in double precision; only relative bone offsets use float matrices. */
        double x = position.point.x;
        double y = position.point.y - entity.getEyeHeight();
        double z = position.point.z;
        Matrix4f matrix = TrackerTransforms.resolve(entities, entity, form, bones, head, x, y, z, transition);
        double scale = Math.max(0.001D, Math.abs(form.transform.get().scale.y));
        Vector3d eyes = new Matrix4d(matrix).transformPosition(new Vector3d(0D, (entity.getEyeHeight() - 1.5D) / scale, 0D));
        Matrix3d rotation = new Matrix3d(new Matrix4f(matrix).normalize3x3());
        Vector3d angles = MatrixUtils.RotationOrder.YXZ.getEulerAngles(rotation);
        position.point.set(x + eyes.x, y + eyes.y, z + eyes.z);
        position.angle.set((float) Math.toDegrees(-angles.y) - 180F,
            (float) Math.toDegrees(angles.x), (float) Math.toDegrees(angles.z), position.angle.fov);
        return true;
    }

    private PovHeadCamera()
    {}
}
