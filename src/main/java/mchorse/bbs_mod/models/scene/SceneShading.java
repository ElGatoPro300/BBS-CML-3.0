package mchorse.bbs_mod.models.scene;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** SNB smooth shading welds normals by position within a node, including across material seams. */
public final class SceneShading
{
    private record Vertex(int node, float x, float y, float z) {}

    public static ModelScene smooth(ModelScene scene)
    {
        Map<Vertex, Vector3f> base = accumulate(scene, null);
        Set<String> names = new TreeSet<>();
        for (ModelScene.Primitive primitive : scene.primitives()) names.addAll(primitive.morphs().keySet());
        Map<String, Map<Vertex, Vector3f>> morphed = new HashMap<>();
        for (String name : names) morphed.put(name, accumulate(scene, name));
        List<ModelScene.Primitive> output = new ArrayList<>();
        for (ModelScene.Primitive primitive : scene.primitives())
        {
            float[] normals = normals(primitive, base);
            Map<String, ModelScene.Morph> morphs = new LinkedHashMap<>();
            for (Map.Entry<String, ModelScene.Morph> entry : primitive.morphs().entrySet())
            {
                float[] directions = normals(primitive, morphed.get(entry.getKey()));
                for (int component = 0; component < directions.length; component++) directions[component] -= normals[component];
                morphs.put(entry.getKey(), new ModelScene.Morph(entry.getValue().positions(), directions));
            }
            output.add(new ModelScene.Primitive(primitive.node(), primitive.skin(), primitive.material(), primitive.positions(), normals,
                primitive.uv(), primitive.indices(), primitive.joints(), primitive.weights(), morphs));
        }
        return new ModelScene(scene.nodes(), output, scene.skins(), scene.materials(), scene.clips());
    }

    private static Map<Vertex, Vector3f> accumulate(ModelScene scene, String morph)
    {
        Map<Vertex, Vector3f> sums = new HashMap<>();
        for (ModelScene.Primitive primitive : scene.primitives())
        {
            ModelScene.Morph shape = morph == null ? null : primitive.morphs().get(morph);
            int[] indices = primitive.indices();
            for (int triangle = 0; triangle < indices.length; triangle += 3)
            {
                Vector3f a = position(primitive, shape, indices[triangle]);
                Vector3f b = position(primitive, shape, indices[triangle + 1]);
                Vector3f c = position(primitive, shape, indices[triangle + 2]);
                Vector3f normal = b.sub(a).cross(c.sub(a));
                if (normal.lengthSquared() > 0F) normal.normalize();
                for (int corner = 0; corner < 3; corner++) sums.computeIfAbsent(key(primitive, indices[triangle + corner]), ignored -> new Vector3f()).add(normal);
            }
        }
        for (Vector3f normal : sums.values()) if (normal.lengthSquared() > 0F) normal.normalize();
        return sums;
    }

    private static Vector3f position(ModelScene.Primitive primitive, ModelScene.Morph morph, int vertex)
    {
        Vector3f result = new Vector3f(primitive.positions()[vertex * 3], primitive.positions()[vertex * 3 + 1], primitive.positions()[vertex * 3 + 2]);
        if (morph != null) result.add(morph.positions()[vertex * 3], morph.positions()[vertex * 3 + 1], morph.positions()[vertex * 3 + 2]);
        return result;
    }

    private static Vertex key(ModelScene.Primitive primitive, int vertex)
    {
        return new Vertex(primitive.node(), primitive.positions()[vertex * 3], primitive.positions()[vertex * 3 + 1], primitive.positions()[vertex * 3 + 2]);
    }

    private static float[] normals(ModelScene.Primitive primitive, Map<Vertex, Vector3f> sums)
    {
        float[] output = new float[primitive.positions().length];
        for (int vertex = 0; vertex < output.length / 3; vertex++)
        {
            Vector3f normal = sums.getOrDefault(key(primitive, vertex), new Vector3f(0F, 1F, 0F));
            output[vertex * 3] = normal.x;
            output[vertex * 3 + 1] = normal.y;
            output[vertex * 3 + 2] = normal.z;
        }
        return output;
    }

    private SceneShading()
    {}
}
