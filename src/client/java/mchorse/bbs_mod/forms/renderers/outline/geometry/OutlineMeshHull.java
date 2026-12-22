package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelData;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.render.CubicCubeRenderer;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The hull of the meshes of one group of a cubic model (the OBJ parts of a composite model: each material is a group of its own, see docs/architecture/outline-geometry-obj-meshes-blueprint.md,
 * OM0). It is the hull of {@link OutlineRecordedHull} (the welded vertices, the push along the miter of each corner, the copies and walls of open edges, see {@link OutlineHullLayout}) made from the
 * triangles of the meshes in the rest space of the model, in blocks, as the VAO of the group has them, and posed again when the values of the shape keys change. One VAO for each width that was
 * asked for, the oldest dropped. Render thread only for {@link #shell}.
 */
public final class OutlineMeshHull
{
    /** The widths kept at once; a width that is animated replaces the oldest. */
    private static final int MAX_WIDTHS = 6;
    /** The rounding of a width (in model pixels) to a key: a sixty-fourth of a pixel, as the shells of the cubes. */
    private static final float STEP = 64F;

    private final OutlineHullLayout layout;
    /** The vertices of the meshes at rest (three floats each, in blocks) and their normals. */
    private final float[] rest;
    private final float[] restNormals;
    /** What each shape key adds at full value to the positions and the normals of the vertices of the meshes that have it (zero for the others). */
    private final Map<String, float[][]> shapes;
    /** The positions and the normals of the pose in course. */
    private final float[] posed;
    private final float[] posedNormals;
    /** The positions of a width, made again for each width and pose: kept so a frame does not allocate them. */
    private final float[] extruded;
    private final byte[] sides;
    /** The volume of the box around the meshes at rest, in cubic model pixels, for the order of the shells of the groups (the biggest first). */
    private final float volume;
    private final LinkedHashMap<Integer, Shell> shells = new LinkedHashMap<>(8, 0.75F, true);
    /** The values of the shape keys the pose was made for; {@code null} before the first one. */
    private Map<String, Float> posedKeys;
    private int pose;

    /** One width of the hull: its VAO, the positions it was given and the pose it was made for. */
    public static final class Shell
    {
        private final ModelVAO vao;
        private final float[] positions;
        private int pose = -1;

        private Shell(ModelVAO vao, int count)
        {
            this.vao = vao;
            this.positions = new float[count * 3];
            this.vao.setPositions(this.positions);
        }

        /** @return the VAO of the hull at this width; its positions ({@link ModelVAO#getPositions}) are the ones of the pose, for the colors and the coordinate of a gradient */
        public ModelVAO vao()
        {
            return this.vao;
        }
    }

    /** @return the hull of the meshes of the group, or {@code null} when it has none (or no triangle) */
    public static OutlineMeshHull of(Model model, ModelGroup group)
    {
        int triangles = 0;

        for (ModelMesh mesh : group.meshes)
        {
            triangles += mesh.baseData.vertices.size() / 3;
        }

        return triangles == 0 ? null : new OutlineMeshHull(model, group, triangles * 3);
    }

    private static float volumeOf(float[] positions)
    {
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

        for (int i = 0; i + 2 < positions.length; i += 3)
        {
            for (int axis = 0; axis < 3; axis++)
            {
                min[axis] = Math.min(min[axis], positions[i + axis]);
                max[axis] = Math.max(max[axis], positions[i + axis]);
            }
        }

        return (max[0] - min[0]) * 16F * (max[1] - min[1]) * 16F * (max[2] - min[2]) * 16F;
    }

    /**
     * Moves the U of each triangle by a whole number so the smallest one is between 0 and 1. The program of the outline reads the side of a cube and whether a face is exact from the whole part of
     * the U ({@code outline_geometry.vsh}), and the UV of an OBJ often go past 1 (a texture that repeats): left as they were, the cut and the color of the texture would be shifted, or turned off
     * from a U of 15.5. A whole number changes no texel of a texture that repeats (the wrap of the textures of the mod), and the three vertices of a triangle move together, so the image between
     * them is the same.
     */
    private static void wrapU(float[] texCoords)
    {
        for (int triangle = 0; triangle + 5 < texCoords.length; triangle += 6)
        {
            float shift = (float) Math.floor(Math.min(texCoords[triangle], Math.min(texCoords[triangle + 2], texCoords[triangle + 4])));

            texCoords[triangle] -= shift;
            texCoords[triangle + 2] -= shift;
            texCoords[triangle + 4] -= shift;
        }
    }

    private OutlineMeshHull(Model model, ModelGroup group, int vertices)
    {
        float[] texCoords = new float[vertices * 2];
        float width = model.textureWidth <= 0 ? 1F : model.textureWidth;
        float height = model.textureHeight <= 0 ? 1F : model.textureHeight;
        int at = 0;

        this.rest = new float[vertices * 3];
        this.restNormals = new float[vertices * 3];
        this.shapes = new HashMap<>();

        for (ModelMesh mesh : group.meshes)
        {
            Transform transform = Transform.of(mesh);
            int count = mesh.baseData.vertices.size() - mesh.baseData.vertices.size() % 3;

            for (int i = 0; i < count; i++)
            {
                transform.position(mesh.baseData.vertices.get(i), this.rest, (at + i) * 3);
                transform.normal(mesh.baseData.normals.get(i), this.restNormals, (at + i) * 3);
                texCoords[(at + i) * 2] = mesh.baseData.uvs.get(i).x / width;
                texCoords[(at + i) * 2 + 1] = mesh.baseData.uvs.get(i).y / height;
            }

            for (Map.Entry<String, ModelData> entry : mesh.data.entrySet())
            {
                float[][] shape = this.shapes.computeIfAbsent(entry.getKey(), (key) -> new float[][] {new float[vertices * 3], new float[vertices * 3]});

                this.addShape(transform, mesh.baseData, entry.getValue(), count, at, shape);
            }

            at += count;
        }

        wrapU(texCoords);

        this.layout = new OutlineHullLayout(this.rest, this.restNormals, texCoords, null, null);
        this.posed = this.rest.clone();
        this.posedNormals = this.restNormals.clone();
        this.extruded = new float[this.layout.total() * 3];
        this.sides = OutlineFaceSelection.sidesOf(this.layout.restNormals());
        this.volume = volumeOf(this.rest);
        this.pose(Map.of());
    }

    /** Keeps what a shape key adds to each vertex of a mesh, in the rest space of the model (the key moves the vertex before the mesh is turned, as {@code CubicCubeRenderer#renderMesh} does). */
    private void addShape(Transform transform, ModelData base, ModelData key, int count, int at, float[][] shape)
    {
        float[] from = new float[3];
        float[] to = new float[3];

        for (int i = 0; i < count; i++)
        {
            transform.position(base.vertices.get(i), from, 0);
            transform.position(key.vertices.get(i), to, 0);

            for (int axis = 0; axis < 3; axis++)
            {
                shape[0][(at + i) * 3 + axis] = to[axis] - from[axis];
            }

            transform.normal(base.normals.get(i), from, 0);
            transform.normal(key.normals.get(i), to, 0);

            for (int axis = 0; axis < 3; axis++)
            {
                shape[1][(at + i) * 3 + axis] = to[axis] - from[axis];
            }
        }
    }

    /**
     * Poses the hull for the values of the shape keys (the ones of the form), when they differ from the ones of the last pose: the positions and the normals of the meshes move as they do in
     * the draw of the body, and every width is pushed again the next time it is asked for.
     *
     * @param keys the shape keys of the form, or {@code null} for none
     */
    public void pose(ShapeKeys keys)
    {
        this.pose(keys == null ? Map.of() : keys.shapeKeys);
    }

    private void pose(Map<String, Float> keys)
    {
        Map<String, Float> values = new HashMap<>();

        for (Map.Entry<String, Float> entry : keys.entrySet())
        {
            if (this.shapes.containsKey(entry.getKey()) && entry.getValue() != null && entry.getValue() != 0F)
            {
                values.put(entry.getKey(), entry.getValue());
            }
        }

        if (values.equals(this.posedKeys))
        {
            return;
        }

        System.arraycopy(this.rest, 0, this.posed, 0, this.rest.length);
        System.arraycopy(this.restNormals, 0, this.posedNormals, 0, this.restNormals.length);

        for (Map.Entry<String, Float> entry : values.entrySet())
        {
            float[][] shape = this.shapes.get(entry.getKey());
            float value = entry.getValue();

            for (int i = 0; i < this.posed.length; i++)
            {
                this.posed[i] += shape[0][i] * value;
                this.posedNormals[i] += shape[1][i] * value;
            }
        }

        this.layout.pose(this.posed);
        this.layout.light(OutlineWeld.smooth(this.posed, this.posedNormals));
        this.posedKeys = values;
        this.pose++;
    }

    /**
     * @param width the distance of the hull from the meshes, in model pixels
     * @return the hull at that width in the pose of the last {@link #pose}, made or pushed again if needed
     */
    public Shell shell(float width)
    {
        int key = Math.max(1, Math.round(width * STEP));
        Shell shell = this.shells.get(key);

        if (shell == null)
        {
            shell = new Shell(this.create(), this.layout.total());
            this.shells.put(key, shell);
            this.trim(shell);
        }

        if (shell.pose != this.pose)
        {
            this.layout.extrude(this.posed, key / STEP / 16F, this.extruded);
            System.arraycopy(this.extruded, 0, shell.positions, 0, this.extruded.length);
            shell.vao.updateGeometry(this.extruded, this.layout.inward());
            shell.vao.setData(new ModelVAOData(shell.positions, this.layout.inward(), null, this.layout.restTexCoords()));
            shell.pose = this.pose;
        }

        return shell;
    }

    /** @return the volume of the box around the meshes at rest, in cubic model pixels (the measure the shells of the cubes are ordered by) */
    public float volume()
    {
        return this.volume;
    }

    /** @return the vertices of the hull without its walls (the mesh and the copies of the sheets with an open edge): a layer that does not ask for the walls draws these only */
    public int firstWall()
    {
        return this.layout.base();
    }

    /** @return every vertex of the hull, walls included */
    public int vertexCount()
    {
        return this.layout.total();
    }

    private ModelVAO create()
    {
        ModelVAO vao = new ModelVAO(new ModelVAOData(this.layout.restPositions().clone(), this.layout.restNormals().clone(), new float[this.layout.total() * 4], this.layout.restTexCoords().clone()));
        List<int[]> pieces = new ArrayList<>();

        pieces.add(new int[] {0, this.layout.base()});

        if (this.layout.total() > this.layout.base())
        {
            pieces.add(new int[] {this.layout.base(), this.layout.total() - this.layout.base()});
        }

        int[] first = new int[pieces.size()];
        int[] size = new int[pieces.size()];

        for (int i = 0; i < first.length; i++)
        {
            first[i] = pieces.get(i)[0];
            size[i] = pieces.get(i)[1];
        }

        vao.setPieces(first, size, new float[first.length * 3]);
        vao.setSides(this.sides);

        return vao;
    }

    /** Deletes the widths that are not the newest ones. */
    private void trim(Shell keep)
    {
        Iterator<Shell> iterator = this.shells.values().iterator();

        while (this.shells.size() > MAX_WIDTHS && iterator.hasNext())
        {
            Shell eldest = iterator.next();

            if (eldest == keep)
            {
                break;
            }

            iterator.remove();
            eldest.vao.delete();
        }
    }

    public void delete()
    {
        for (Shell shell : this.shells.values())
        {
            shell.vao.delete();
        }

        this.shells.clear();
    }

    /** The turn of a mesh around its origin ({@code origin} and {@code rotate}, in model pixels and degrees), applied as the draw of the body applies it, and the scale to blocks. */
    private record Transform(Matrix4f position, Matrix3f normal)
    {
        static Transform of(ModelMesh mesh)
        {
            MatrixStack stack = new MatrixStack();

            CubicCubeRenderer.moveToPivot(stack, mesh.origin);
            CubicCubeRenderer.rotate(stack, mesh.rotate);
            CubicCubeRenderer.moveBackFromPivot(stack, mesh.origin);

            return new Transform(new Matrix4f(stack.peek().getPositionMatrix()), new Matrix3f(stack.peek().getNormalMatrix()));
        }

        void position(Vector3f vertex, float[] out, int at)
        {
            Vector4f point = this.position.transform(new Vector4f(vertex.x / 16F, vertex.y / 16F, vertex.z / 16F, 1F));

            out[at] = point.x;
            out[at + 1] = point.y;
            out[at + 2] = point.z;
        }

        void normal(Vector3f normal, float[] out, int at)
        {
            Vector3f turned = this.normal.transform(new Vector3f(normal));

            out[at] = turned.x;
            out[at + 1] = turned.y;
            out[at + 2] = turned.z;
        }
    }
}
