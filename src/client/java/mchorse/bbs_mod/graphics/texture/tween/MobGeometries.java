package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.mob.MobFaceRecorder;
import mchorse.bbs_mod.forms.renderers.mob.MobRestFaces;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The faces of the mobs a wave has crossed, taken once from their renderers. A mob is known by an id no model has, which the
 * maps of its texels are asked for by.
 */
final class MobGeometries
{
    private static final String PREFIX = "mob|";

    private final Map<String, ModelBindingGeometry.ExtractedGeometry> geometries = new HashMap<>();

    static String idOf(MobForm form)
    {
        return PREFIX + form.mobID.get() + "|" + form.slim.get() + "|" + form.mobNBT.get();
    }

    static boolean isMob(String id)
    {
        return id.startsWith(PREFIX);
    }

    /** @return the geometry of the mob of a form, drawn the first time; {@code null} while it cannot be */
    synchronized ModelBindingGeometry.ExtractedGeometry of(MobForm form)
    {
        String id = idOf(form);
        ModelBindingGeometry.ExtractedGeometry geometry = this.geometries.get(id);

        if (geometry == null)
        {
            geometry = geometryOf(MobRestFaces.of(form));

            if (geometry != null)
            {
                this.geometries.put(id, geometry);
            }
        }

        return geometry;
    }

    /** @return the geometry already taken for an id; it draws nothing, so it may be asked for in the middle of a draw */
    synchronized ModelBindingGeometry.ExtractedGeometry known(String id)
    {
        return this.geometries.get(id);
    }

    synchronized void clear()
    {
        this.geometries.clear();
    }

    /** Two faces for each quad; {@code null} for none. */
    static ModelBindingGeometry.ExtractedGeometry geometryOf(List<float[]> quads)
    {
        List<ModelBindingGeometry.SurfaceTriangle> faces = new ArrayList<>(quads.size() * 2);

        for (float[] quad : quads)
        {
            faces.add(face(quad, 0, 1, 2));
            faces.add(face(quad, 0, 2, 3));
        }

        return faces.isEmpty() ? null : ModelBindingGeometry.of(faces);
    }

    private static ModelBindingGeometry.SurfaceTriangle face(float[] quad, int a, int b, int c)
    {
        int i = a * MobFaceRecorder.CORNER;
        int j = b * MobFaceRecorder.CORNER;
        int k = c * MobFaceRecorder.CORNER;

        return new ModelBindingGeometry.SurfaceTriangle(
            quad[i], quad[i + 1], quad[i + 2], quad[i + 3], quad[i + 4],
            quad[j], quad[j + 1], quad[j + 2], quad[j + 3], quad[j + 4],
            quad[k], quad[k + 1], quad[k + 2], quad[k + 3], quad[k + 4],
            ""
        );
    }
}
