package mchorse.bbs_mod.models.scene;

import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJLoader;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/** Expands material primitives once; frame updates reuse the resulting arrays. */
public final class SceneMeshCompiler
{
    public record Mesh(BOBJLoader.CompiledData data, Map<String, ModelScene.Morph> morphs,
                       float[] bindPositions, float[] bindNormals, ModelScene.Primitive source) {}

    /** A node smaller than this in the file is hidden by its size, until an animation shows it. */
    private static final float HIDDEN = 0.005F;

    private SceneMeshCompiler()
    {}

    public static Mesh compile(ModelScene.Primitive primitive, ModelScene scene, SceneRig rig)
    {
        int count = primitive.indices().length;
        float[] positions = expand(primitive.positions(), primitive.indices(), 3);
        float[] normals = primitive.normals().length == 0 ? normals(positions) : expand(primitive.normals(), primitive.indices(), 3);
        float[] uv = expand(primitive.uv(), primitive.indices(), 2);
        int[] bones = new int[count * 4];
        float[] weights = new float[count * 4];
        ModelScene.Skin skin = primitive.skin() < 0 ? null : scene.skins().get(primitive.skin());

        for (int vertex = 0; vertex < count; vertex++)
        {
            int source = primitive.indices()[vertex];
            boolean weighted = false;

            for (int slot = 0; slot < 4; slot++)
            {
                float weight = skin == null ? 0F : primitive.weights()[source * 4 + slot];

                if (weight > 0F)
                {
                    int joint = primitive.joints()[source * 4 + slot];
                    bones[vertex * 4 + slot] = rig.bone(skin.joints()[joint]).index;
                    weights[vertex * 4 + slot] = weight;
                    weighted = true;
                }
            }

            if (!weighted)
            {
                bones[vertex * 4] = rig.bone(primitive.node()).index;
                weights[vertex * 4] = 1F;
            }
        }

        BOBJArmature palette = new BOBJArmature("primitive");
        palette.orderedBones.addAll(rig.armature().orderedBones);
        palette.matrices = new Matrix4f[scene.nodes().size()];
        for (int bone = 0; bone < palette.matrices.length; bone++) palette.matrices[bone] = new Matrix4f();
        BOBJLoader.BOBJMesh mesh = new BOBJLoader.BOBJMesh("primitive");
        mesh.armature = palette;
        BOBJLoader.CompiledData data = new BOBJLoader.CompiledData(positions.clone(), uv, normals.clone(), weights, bones, new int[0], mesh);
        Map<String, ModelScene.Morph> morphs = new LinkedHashMap<>();

        for (Map.Entry<String, ModelScene.Morph> entry : primitive.morphs().entrySet())
        {
            morphs.put(entry.getKey(), new ModelScene.Morph(expand(entry.getValue().positions(), primitive.indices(), 3), expand(entry.getValue().normals(), primitive.indices(), 3)));
        }

        return new Mesh(data, morphs, positions, normals, primitive);
    }

    public static void updatePalette(Mesh mesh, ModelScene scene, SceneRig rig)
    {
        Matrix4f[] palette = mesh.data().mesh.armature.matrices;

        fillPalette(palette, mesh, scene, rig, bone -> bone.mat);

        for (int node = 0; node < scene.nodes().size(); node++) rig.bone(node).shape(palette[rig.bone(node).index]);
    }

    /**
     * The palette of a mesh with no pose.
     *
     * @param open the nodes of {@link #openNodes}, or {@code null} for the ones of the file
     */
    public static Matrix4f[] restPalette(Mesh mesh, ModelScene scene, SceneRig rig, Matrix4f[] open)
    {
        Matrix4f[] palette = new Matrix4f[scene.nodes().size()];

        for (int bone = 0; bone < palette.length; bone++) palette[bone] = new Matrix4f();
        fillPalette(palette, mesh, scene, rig, bone -> open == null ? bone.boneMat : open[bone.index]);

        return palette;
    }

    /**
     * Where each node is with no pose, by the index of its bone, with the ones that are hidden by their size as big as what they hang from.
     *
     * @return {@code null} when none is hidden
     */
    public static Matrix4f[] openNodes(ModelScene scene, SceneRig rig)
    {
        Matrix4f[] locals = new Matrix4f[scene.nodes().size()];
        boolean hidden = false;

        for (int node = 0; node < locals.length; node++)
        {
            Matrix4f local = scene.nodes().get(node).local();

            locals[node] = open(local);
            hidden |= locals[node] != local;
        }

        if (!hidden) return null;

        Matrix4f[] open = new Matrix4f[locals.length];

        for (int node = 0; node < locals.length; node++)
        {
            Matrix4f global = new Matrix4f(locals[node]);

            for (int parent = scene.nodes().get(node).parent(); parent >= 0; parent = scene.nodes().get(parent).parent()) global.mulLocal(locals[parent]);
            open[rig.bone(node).index] = global;
        }

        return open;
    }

    /** @return the matrix with its axes that have no size made one unit long, or itself when all have */
    private static Matrix4f open(Matrix4f local)
    {
        Vector3f[] axes = new Vector3f[3];
        boolean[] lost = new boolean[3];
        boolean hidden = false;

        for (int axis = 0; axis < 3; axis++)
        {
            axes[axis] = local.getColumn(axis, new Vector3f());
            float length = axes[axis].length();

            if (length >= HIDDEN) continue;
            hidden = true;
            lost[axis] = !(length > 0F);
            if (!lost[axis]) axes[axis].normalize();
        }

        if (!hidden) return local;

        for (int axis = 0; axis < 3; axis++)
        {
            if (!lost[axis]) continue;
            /* Square to the other two, so the part is not turned inside out; the one of the file is taken when they do not say */
            Vector3f square = lost[(axis + 1) % 3] || lost[(axis + 2) % 3] ? new Vector3f() : axes[(axis + 1) % 3].cross(axes[(axis + 2) % 3], new Vector3f());
            axes[axis] = square.lengthSquared() > 0F ? square.normalize() : new Vector3f(axis == 0 ? 1F : 0F, axis == 1 ? 1F : 0F, axis == 2 ? 1F : 0F);
            lost[axis] = false;
        }

        return new Matrix4f(local).setColumn(0, new Vector4f(axes[0], 0F)).setColumn(1, new Vector4f(axes[1], 0F)).setColumn(2, new Vector4f(axes[2], 0F));
    }

    private static void fillPalette(Matrix4f[] palette, Mesh mesh, ModelScene scene, SceneRig rig, Function<BOBJBone, Matrix4f> pose)
    {
        for (int node = 0; node < scene.nodes().size(); node++) palette[rig.bone(node).index].set(pose.apply(rig.bone(node)));

        if (mesh.source().skin() >= 0)
        {
            ModelScene.Skin skin = scene.skins().get(mesh.source().skin());

            for (int joint = 0; joint < skin.joints().length; joint++)
            {
                int node = skin.joints()[joint];
                palette[rig.bone(node).index].set(pose.apply(rig.bone(node))).mul(skin.inverseBind()[joint]);
            }
        }
    }

    public static float[] normals(float[] positions)
    {
        float[] normals = new float[positions.length];
        Vector3f first = new Vector3f();
        Vector3f second = new Vector3f();

        for (int offset = 0; offset < positions.length; offset += 9)
        {
            first.set(positions[offset + 3] - positions[offset], positions[offset + 4] - positions[offset + 1], positions[offset + 5] - positions[offset + 2]);
            second.set(positions[offset + 6] - positions[offset], positions[offset + 7] - positions[offset + 1], positions[offset + 8] - positions[offset + 2]);
            first.cross(second);
            if (first.lengthSquared() > 0F) first.normalize();

            for (int vertex = 0; vertex < 3; vertex++)
            {
                normals[offset + vertex * 3] = first.x;
                normals[offset + vertex * 3 + 1] = first.y;
                normals[offset + vertex * 3 + 2] = first.z;
            }
        }

        return normals;
    }

    private static float[] expand(float[] input, int[] indices, int components)
    {
        float[] output = new float[indices.length * components];
        for (int vertex = 0; vertex < indices.length; vertex++) System.arraycopy(input, indices[vertex] * components, output, vertex * components, components);

        return output;
    }
}
