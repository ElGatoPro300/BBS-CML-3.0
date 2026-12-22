package mchorse.bbs_mod.camera;

import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.utils.Pair;

import org.joml.Matrix4f;

import io.netty.util.collection.IntObjectMap;

/** Shared anchored bone transform for camera trackers and native POV. */
public final class TrackerTransforms
{
    public static Matrix4f resolve(IntObjectMap<IEntity> entities, IEntity entity, Form form,
        MatrixCache bones, String bone, double x, double y, double z, float transition)
    {
        if (!bones.has(bone))
        {
            return null;
        }

        Matrix4f transform = BaseFilmController.getMatrixForRenderWithRotation(entity, x, y, z, transition);
        Pair<Matrix4f, Float> anchored = BaseFilmController.getTotalMatrix(entities, form.anchor.get(), transform,
            x, y, z, transition, 0);
        return (anchored.a == null ? transform : anchored.a).mul(bones.get(bone).attachment());
    }

    private TrackerTransforms()
    {}
}
