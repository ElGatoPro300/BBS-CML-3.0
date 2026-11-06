package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.bobj.BOBJSkinning;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.utils.pose.BoneTextureRanges;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The outline of a BOBJ model (an emoticon, a skinned mesh): the mesh pushed outwards along its normals by the width, drawn with the
 * front faces culled, so that what is seen of it is the far side and its rim peeks out past the silhouette of the body, as the shell
 * of a cube does. The normals of a mesh are usually hard (a vertex per face at every edge), which would open gaps in the hull, so the
 * hull uses its own normals, the ones of the vertices that share a position averaged, deformed by the same skinning as the mesh. The
 * hull is made on the CPU (the pose of the armature, the positions pushed out by the width) and uploaded as a VAO of the same layout as
 * the shells of the cubes, so every pass of the outline, and every program an effect gives, can draw it. Render thread only.
 */
public final class OutlineBobjHull
{
    /** The widths kept at once; a width that is animated replaces the oldest. */
    private static final int MAX_WIDTHS = 6;
    private static final float STEP = 64F;

    private final BOBJModel model;
    private final BOBJLoader.CompiledData data;
    private final BOBJSkinning skinning;
    private final List<BoneTextureRanges.Range> ranges;
    private final float[] positions;
    private final float[] normals;
    private final float[] inward;
    /** The side each vertex is on (the order of the faces of a cube), from the dominant axis of its normal in the rest pose. */
    private final byte[] sides;
    private final LinkedHashMap<Integer, Shell> shells = new LinkedHashMap<>(8, 0.75F, true);
    private int pose;
    private boolean posed;

    /** One width of the hull: its VAO, and the pose it was made for. */
    private static final class Shell
    {
        private final ModelVAO vao;
        private int pose = -1;

        private Shell(ModelVAO vao)
        {
            this.vao = vao;
        }
    }

    public OutlineBobjHull(BOBJModel model)
    {
        this.model = model;
        this.data = model.getMeshData();
        this.skinning = new BOBJSkinning(this.data.posData, smooth(this.data.posData, this.data.normData), this.data.boneIndexData, this.data.weightData);
        this.ranges = BoneTextureRanges.compile(this.data.boneIndexData, this.data.weightData);
        this.positions = new float[this.data.posData.length];
        this.normals = new float[this.data.normData.length];
        this.inward = new float[this.data.normData.length];
        this.sides = OutlineFaceSelection.sidesOf(this.data.normData);
    }

    /**
     * The normal of every vertex replaced by the average of the normals of the vertices at the same position, so the hull moves as one
     * piece where the mesh has hard edges. A vertex with no usable normal keeps its own.
     */
    static float[] smooth(float[] positions, float[] normals)
    {
        Map<List<Integer>, float[]> sums = new HashMap<>();
        int count = positions.length / 3;

        for (int i = 0; i < count; i++)
        {
            float[] sum = sums.computeIfAbsent(key(positions, i), (key) -> new float[3]);

            sum[0] += normals[i * 3];
            sum[1] += normals[i * 3 + 1];
            sum[2] += normals[i * 3 + 2];
        }

        float[] smooth = new float[normals.length];

        for (int i = 0; i < count; i++)
        {
            float[] sum = sums.get(key(positions, i));
            float length = (float) Math.sqrt(sum[0] * sum[0] + sum[1] * sum[1] + sum[2] * sum[2]);

            if (length > 1.0E-6F)
            {
                smooth[i * 3] = sum[0] / length;
                smooth[i * 3 + 1] = sum[1] / length;
                smooth[i * 3 + 2] = sum[2] / length;
            }
            else
            {
                smooth[i * 3] = normals[i * 3];
                smooth[i * 3 + 1] = normals[i * 3 + 1];
                smooth[i * 3 + 2] = normals[i * 3 + 2];
            }
        }

        return smooth;
    }

    /** The position of a vertex rounded to a ten thousandth of a block, so the vertices at one corner share a key. */
    private static List<Integer> key(float[] positions, int vertex)
    {
        return List.of(Math.round(positions[vertex * 3] * 10000F), Math.round(positions[vertex * 3 + 1] * 10000F), Math.round(positions[vertex * 3 + 2] * 10000F));
    }

    /**
     * Draws the hull at a distance, for the bones of a layer, with the program given; the stack is the one the mesh is drawn with
     * (turned half a turn like the body). The alpha of each bone fades its part of the hull.
     *
     * @param width the distance from the mesh, in model pixels
     * @param bones the bones that are drawn, indexed by bone; {@code null} draws all of them
     * @param faces the color of each side (four floats a side) to give the vertices, or {@code null} for the one color of the draw
     */
    public void draw(ShaderProgram program, MatrixStack stack, float width, boolean[] bones, float r, float g, float b, float a, int light, int overlay, float[] faces)
    {
        Shell shell = this.shell(width);
        List<BOBJBone> armature = this.model.getArmature().orderedBones;
        int cull = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);

        GL11.glCullFace(GL11.GL_FRONT);

        if (faces != null)
        {
            shell.vao.useFaceColors(faces);
        }

        try
        {
            for (int i = 0; i < this.ranges.size(); i++)
            {
                BoneTextureRanges.Range range = this.ranges.get(i);

                if (bones != null && !(range.bone() >= 0 && range.bone() < bones.length && bones[range.bone()]))
                {
                    continue;
                }

                float alpha = a * (range.bone() >= 0 && range.bone() < armature.size() ? armature.get(range.bone()).alpha : 1F);

                if (alpha > 0F)
                {
                    ModelVAORenderer.render(program, shell.vao, stack, r, g, b, alpha, light, overlay, i);
                }
            }
        }
        finally
        {
            if (faces != null)
            {
                shell.vao.clearFaceColors();
            }

            GL11.glCullFace(cull);
        }
    }

    /** The hull at a width, made again when the pose changed since it was made. */
    private Shell shell(float width)
    {
        this.model.getArmature().setupMatrices();

        if (this.skinning.updatePose(this.model.getArmature().matrices) || !this.posed)
        {
            this.pose++;
            this.posed = true;
            this.skinning.deform(this.positions, this.normals);
        }

        int key = Math.round(width * STEP);
        Shell shell = this.shells.get(key);

        if (shell == null)
        {
            shell = new Shell(this.create());
            this.shells.put(key, shell);
            this.trim(shell);
        }

        if (shell.pose != this.pose)
        {
            this.fill(shell, key / STEP / 16F);
            shell.pose = this.pose;
        }

        return shell;
    }

    private ModelVAO create()
    {
        int count = this.data.posData.length / 3;
        ModelVAO vao = new ModelVAO(new ModelVAOData(this.data.posData.clone(), this.data.normData.clone(), new float[count * 4], this.data.texData));
        int[] first = new int[this.ranges.size()];
        int[] size = new int[this.ranges.size()];

        for (int i = 0; i < first.length; i++)
        {
            first[i] = this.ranges.get(i).first();
            size[i] = this.ranges.get(i).count();
        }

        vao.setPieces(first, size, new float[first.length * 3]);
        vao.setSides(this.sides);

        return vao;
    }

    /** Pushes every vertex out along its normal by a distance in blocks, and keeps the normal that points into the mesh for the light. */
    private void fill(Shell shell, float distance)
    {
        float[] extruded = new float[this.positions.length];

        for (int i = 0; i < this.positions.length / 3; i++)
        {
            float x = this.normals[i * 3];
            float y = this.normals[i * 3 + 1];
            float z = this.normals[i * 3 + 2];
            float length = (float) Math.sqrt(x * x + y * y + z * z);
            float scale = length > 1.0E-6F ? 1F / length : 0F;

            extruded[i * 3] = this.positions[i * 3] + x * scale * distance;
            extruded[i * 3 + 1] = this.positions[i * 3 + 1] + y * scale * distance;
            extruded[i * 3 + 2] = this.positions[i * 3 + 2] + z * scale * distance;
            this.inward[i * 3] = -x * scale;
            this.inward[i * 3 + 1] = -y * scale;
            this.inward[i * 3 + 2] = -z * scale;
        }

        shell.vao.updateGeometry(extruded, this.inward);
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
}
