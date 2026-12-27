package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.bobj.BOBJMeshPart;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The box of a model for masks that are relative to the form: the box of its geometry at rest (the cubes of a cubic
 * model, the vertices of a BOBJ one), in the space the model is drawn in, so the mask does not move while the model
 * animates. A model with no such geometry gets the box of a person.
 */
public final class ModelColorBounds
{
    /** A person: a block wide and two blocks tall. */
    private static final ColorBounds FALLBACK = new ColorBounds(-0.5D, 0D, -0.5D, 0.5D, 2D, 0.5D);

    private static final Map<Object, ColorBounds> CACHE = new WeakHashMap<>();

    private ModelColorBounds()
    {}

    public static ColorBounds of(Object model)
    {
        ColorBounds cached = CACHE.get(model);

        if (cached == null)
        {
            cached = compute(model);
            CACHE.put(model, cached);
        }

        return cached;
    }

    private static ColorBounds compute(Object model)
    {
        double[] box = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};

        if (model instanceof Model cubic)
        {
            for (ModelGroup group : cubic.getAllGroups())
            {
                for (ModelCube cube : group.cubes)
                {
                    grow(box, cube.origin.x / 16D, cube.origin.y / 16D, cube.origin.z / 16D);
                    grow(box, (cube.origin.x + cube.size.x) / 16D, (cube.origin.y + cube.size.y) / 16D, (cube.origin.z + cube.size.z) / 16D);
                }

                /* A model made of meshes (a dragon, a vehicle) has no cubes: its vertices are relative to the origin of the mesh */
                for (ModelMesh mesh : group.meshes)
                {
                    for (Vector3f vertex : mesh.baseData.vertices)
                    {
                        grow(box, (mesh.origin.x + vertex.x) / 16D, (mesh.origin.y + vertex.y) / 16D, (mesh.origin.z + vertex.z) / 16D);
                    }
                }
            }
        }
        else if (model instanceof BOBJModel bobj)
        {
            for (BOBJMeshPart part : bobj.getMeshParts())
            {
                float[] positions = part.atRest().positions();
                /* The meshes of an imported scene are drawn half a turn away from its file */
                float side = part.rest() == null ? 1F : -1F;

                for (int i = 0; i + 2 < positions.length; i += 3)
                {
                    grow(box, positions[i] * side, positions[i + 1], positions[i + 2] * side);
                }
            }
        }

        boolean found = box[0] <= box[3] && box[1] <= box[4] && box[2] <= box[5];

        return found && box[3] - box[0] > 0D && box[4] - box[1] > 0D && box[5] - box[2] > 0D
            ? new ColorBounds(box[0], box[1], box[2], box[3], box[4], box[5]) : FALLBACK;
    }

    private static void grow(double[] box, double x, double y, double z)
    {
        box[0] = Math.min(box[0], x);
        box[1] = Math.min(box[1], y);
        box[2] = Math.min(box[2], z);
        box[3] = Math.max(box[3], x);
        box[4] = Math.max(box[4], y);
        box[5] = Math.max(box[5], z);
    }
}
