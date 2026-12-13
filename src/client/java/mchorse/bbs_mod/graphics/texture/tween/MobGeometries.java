package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.mob.MobFaceRecorder;
import mchorse.bbs_mod.forms.renderers.mob.MobRestFaces;

import net.minecraft.client.MinecraftClient;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The faces of the mobs a wave has crossed, taken once from their renderers. A mob is known by an id no model has, which the
 * maps of its texels are asked for by. A mob that gives none is remembered as well, until the textures are let go of: asking
 * again means making an entity and drawing it, and a wave asks in every pass.
 */
final class MobGeometries
{
    private static final String PREFIX = "mob|";

    private final Map<String, ModelBindingGeometry.ExtractedGeometry> geometries = new HashMap<>();
    private final Map<String, Map<String, Matrix4f>> frames = new HashMap<>();

    static String idOf(MobForm form)
    {
        return PREFIX + form.mobID.get() + "|" + form.slim.get() + "|" + form.mobNBT.get();
    }

    static boolean isMob(String id)
    {
        return id.startsWith(PREFIX);
    }

    /** @return the geometry of the mob of a form, drawn the first time; {@code null} while there is no world or when it has none */
    synchronized ModelBindingGeometry.ExtractedGeometry of(MobForm form)
    {
        String id = idOf(form);

        /* With no world there is no entity to make: that says nothing about the mob, so it is not remembered */
        if (this.geometries.containsKey(id) || MinecraftClient.getInstance().world == null)
        {
            return this.geometries.get(id);
        }

        MobRestFaces.Rest rest = MobRestFaces.recorded(form);
        ModelBindingGeometry.ExtractedGeometry geometry = geometryOf(rest.quads(), rest.bones());

        this.geometries.put(id, geometry);
        this.frames.put(id, rest.frames());

        return geometry;
    }

    /** @return where the bones of the mob of a form stand at rest, in the space of the form, once its geometry has been taken */
    synchronized Map<String, Matrix4f> frames(MobForm form)
    {
        return this.frames.getOrDefault(idOf(form), Map.of());
    }

    /** @return the geometry already taken for an id; it draws nothing, so it may be asked for in the middle of a draw */
    synchronized ModelBindingGeometry.ExtractedGeometry known(String id)
    {
        return this.geometries.get(id);
    }

    synchronized void clear()
    {
        this.frames.clear();
        this.geometries.clear();
    }

    /** Two faces for each quad; {@code null} for none. */
    static ModelBindingGeometry.ExtractedGeometry geometryOf(List<float[]> quads)
    {
        return geometryOf(quads, List.of());
    }

    /** Two faces for each quad, each of the bone of its quad; {@code null} for none. */
    static ModelBindingGeometry.ExtractedGeometry geometryOf(List<float[]> quads, List<String> bones)
    {
        List<ModelBindingGeometry.SurfaceTriangle> faces = new ArrayList<>(quads.size() * 2);

        for (int i = 0; i < quads.size(); i++)
        {
            String bone = i < bones.size() ? bones.get(i) : "";

            faces.add(face(quads.get(i), 0, 1, 2, bone));
            faces.add(face(quads.get(i), 0, 2, 3, bone));
        }

        return faces.isEmpty() ? null : ModelBindingGeometry.of(faces);
    }

    private static ModelBindingGeometry.SurfaceTriangle face(float[] quad, int a, int b, int c, String bone)
    {
        int i = a * MobFaceRecorder.CORNER;
        int j = b * MobFaceRecorder.CORNER;
        int k = c * MobFaceRecorder.CORNER;

        return new ModelBindingGeometry.SurfaceTriangle(
            quad[i], quad[i + 1], quad[i + 2], quad[i + 3], quad[i + 4],
            quad[j], quad[j + 1], quad[j + 2], quad[j + 3], quad[j + 4],
            quad[k], quad[k + 1], quad[k + 2], quad[k + 3], quad[k + 4],
            "", bone
        );
    }
}
