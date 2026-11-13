package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.bobj.BOBJSkinning;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.pose.BoneTextureRanges;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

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
    /** The corners of a copy of a face, in the order that turns its winding around. */
    private static final int[] BACK_ORDER = {0, 2, 1};

    private final BOBJModel model;
    private final BOBJLoader.CompiledData data;
    private final BOBJSkinning skinning;
    private final OutlineBobjMiter miter;
    private final List<BoneTextureRanges.Range> ranges;
    /** The vertices of the mesh, then the corners of the copies of the sheets with an open edge (see {@link OutlineBobjMiter}). */
    private final int count;
    private final int total;
    private final float[] positions;
    private final float[] normals;
    private final float[] directions;
    private final float[] backDirections;
    /** The walls on the open edges: the vertex of the mesh each corner stands at, the corner of the wall it is, and the push and the normal of each wall for the pose. */
    private final int[] wallSource;
    private final int[] wallCorner;
    private final float[] wallCorners;
    private final float[] wallInward;
    /** The first range of the walls (they come last, so a layer without them stops there). */
    private final int firstWallRange;
    private final float[] inward;
    /** The positions of a width, made again for each width and pose: kept so a frame does not allocate them. */
    private final float[] extruded;
    /** The rest pose of the vertices and the copies: positions, normals, UV. */
    private final float[] restPositions;
    private final float[] restNormals;
    private final float[] restTexCoords;
    /** The side each vertex is on (the order of the faces of a cube), from the dominant axis of its normal in the rest pose. */
    private final byte[] sides;
    private final LinkedHashMap<Integer, Shell> shells = new LinkedHashMap<>(8, 0.75F, true);
    private int pose;
    private boolean posed;

    /** One width of the hull: its VAO, and the pose it was made for. */
    private static final class Shell
    {
        private final ModelVAO vao;
        /** The positions the hull has at this width and pose (the ones its VAO was given), for the colors and the coordinate of a gradient. */
        private final float[] positions;
        private int pose = -1;

        private Shell(ModelVAO vao, int count)
        {
            this.vao = vao;
            this.positions = new float[count * 3];
        }
    }

    public OutlineBobjHull(BOBJModel model)
    {
        this.model = model;
        this.data = model.getMeshData();
        this.skinning = new BOBJSkinning(this.data.posData, smooth(this.data.posData, this.data.normData), this.data.boneIndexData, this.data.weightData);
        this.miter = new OutlineBobjMiter(this.data.posData, this.data.normData, this.data.boneIndexData, this.data.weightData);
        this.count = this.data.posData.length / 3;

        int[] backs = this.miter.backs();
        int[] walls = this.miter.wallEdges();
        int base = this.count + backs.length * 3;

        this.total = base + walls.length * 6;
        this.positions = new float[this.data.posData.length];
        this.normals = new float[this.data.normData.length];
        this.directions = new float[this.data.posData.length];
        this.backDirections = new float[backs.length * 9];
        this.wallSource = new int[walls.length * 6];
        this.wallCorner = new int[walls.length * 6];
        this.wallCorners = new float[walls.length * 12];
        this.wallInward = new float[walls.length * 3];
        this.inward = new float[this.total * 3];
        this.extruded = new float[this.total * 3];
        this.restPositions = new float[this.total * 3];
        this.restNormals = new float[this.total * 3];
        this.restTexCoords = new float[this.total * 2];

        int[] bones = new int[backs.length * 12];
        float[] weights = new float[backs.length * 12];
        int[] wallBones = new int[walls.length * 24];
        float[] wallWeights = new float[walls.length * 24];

        System.arraycopy(this.data.posData, 0, this.restPositions, 0, this.count * 3);
        System.arraycopy(this.data.normData, 0, this.restNormals, 0, this.count * 3);
        System.arraycopy(this.data.texData, 0, this.restTexCoords, 0, Math.min(this.count * 2, this.data.texData.length));

        for (int i = 0; i < backs.length; i++)
        {
            for (int c = 0; c < 3; c++)
            {
                int source = backs[i] * 3 + BACK_ORDER[c];
                int to = this.count + i * 3 + c;

                this.restPositions[to * 3] = this.data.posData[source * 3];
                this.restPositions[to * 3 + 1] = this.data.posData[source * 3 + 1];
                this.restPositions[to * 3 + 2] = this.data.posData[source * 3 + 2];
                this.restNormals[to * 3] = -this.data.normData[source * 3];
                this.restNormals[to * 3 + 1] = -this.data.normData[source * 3 + 1];
                this.restNormals[to * 3 + 2] = -this.data.normData[source * 3 + 2];

                if (source * 2 + 1 < this.data.texData.length)
                {
                    this.restTexCoords[to * 2] = this.data.texData[source * 2];
                    this.restTexCoords[to * 2 + 1] = this.data.texData[source * 2 + 1];
                }

                System.arraycopy(this.data.boneIndexData, source * 4, bones, (i * 3 + c) * 4, 4);
                System.arraycopy(this.data.weightData, source * 4, weights, (i * 3 + c) * 4, 4);
            }
        }

        /* The walls: six vertices an edge (two triangles of the four corners), the position and the UV of the vertex of the edge they stand at */
        float[] restInward = new float[walls.length * 3];

        this.miter.directions(this.data.posData, new float[this.count * 3], new float[backs.length * 9]);
        this.miter.walls(this.data.posData, new float[this.count * 3], new float[walls.length * 12], restInward);

        for (int w = 0; w < walls.length; w++)
        {
            int t = walls[w] / 3;
            int e = walls[w] % 3;
            int[] order = this.miter.wallFlipped(w) ? new int[] {0, 1, 2, 0, 2, 3} : new int[] {0, 2, 1, 0, 3, 2};

            for (int v = 0; v < 6; v++)
            {
                int corner = order[v];
                int source = t * 3 + (corner == 0 || corner == 3 ? e : (e + 1) % 3);
                int to = base + w * 6 + v;

                this.wallSource[w * 6 + v] = source;
                this.wallCorner[w * 6 + v] = w * 4 + corner;
                this.restPositions[to * 3] = this.data.posData[source * 3];
                this.restPositions[to * 3 + 1] = this.data.posData[source * 3 + 1];
                this.restPositions[to * 3 + 2] = this.data.posData[source * 3 + 2];
                this.restNormals[to * 3] = -restInward[w * 3];
                this.restNormals[to * 3 + 1] = -restInward[w * 3 + 1];
                this.restNormals[to * 3 + 2] = -restInward[w * 3 + 2];

                if (source * 2 + 1 < this.data.texData.length)
                {
                    this.restTexCoords[to * 2] = this.data.texData[source * 2];
                    this.restTexCoords[to * 2 + 1] = this.data.texData[source * 2 + 1];
                }

                System.arraycopy(this.data.boneIndexData, source * 4, wallBones, (w * 6 + v) * 4, 4);
                System.arraycopy(this.data.weightData, source * 4, wallWeights, (w * 6 + v) * 4, 4);
            }
        }

        List<BoneTextureRanges.Range> all = new ArrayList<>(BoneTextureRanges.compile(this.data.boneIndexData, this.data.weightData));

        for (BoneTextureRanges.Range range : BoneTextureRanges.compile(bones, weights))
        {
            all.add(new BoneTextureRanges.Range(range.first() + this.count, range.count(), range.bone()));
        }

        this.firstWallRange = all.size();

        for (BoneTextureRanges.Range range : BoneTextureRanges.compile(wallBones, wallWeights))
        {
            all.add(new BoneTextureRanges.Range(range.first() + base, range.count(), range.bone()));
        }

        this.ranges = List.copyOf(all);
        this.sides = OutlineFaceSelection.sidesOf(this.restNormals);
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
     * @param painted the gradient for a program that only reads the color of the vertices (a shader pack, an effect): the coordinate of each vertex along it as the UV (the texture of the gradient
     *                gives the exact color of each pixel) or its color, or {@code null}
     */
    public void draw(ShaderProgram program, MatrixStack stack, float width, boolean[] bones, float r, float g, float b, float a, int light, int overlay, float[] faces, OutlineGradientPaint.Vertices painted, boolean walls)
    {
        Shell shell = this.shell(width);
        List<BOBJBone> armature = this.model.getArmature().orderedBones;
        int cull = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);

        GL11.glCullFace(GL11.GL_FRONT);

        boolean byUv = painted != null && faces == null && painted.byTexture();

        if (faces != null)
        {
            shell.vao.useFaceColors(faces);
        }
        else if (byUv)
        {
            shell.vao.useVertexUv(OutlineGradientPaint.vertexUv(painted, shell.positions));
        }
        else if (painted != null)
        {
            shell.vao.useVertexColors(OutlineGradientPaint.vertexColors(painted, shell.positions));
        }

        boolean[] active = this.model.getVao() == null ? null : this.model.getVao().getBoneFilter();
        BoneImages images = BoneImages.of(OutlineBoneTextures.bones(), OutlineBoneTextures.base());

        /* The ranges that follow one another and are drawn alike (the same alpha, the same texture) are one draw: a hull of a thousand ranges was a thousand draws a pass, each with its uniforms */
        int first = -1;
        int count = 0;
        float runAlpha = 0F;
        Link runTexture = null;
        String runBone = null;

        try
        {
            for (int i = 0; i < this.ranges.size(); i++)
            {
                BoneTextureRanges.Range range = this.ranges.get(i);

                /* The walls are the last ranges: a layer that does not ask for them is done */
                if (!walls && i >= this.firstWallRange)
                {
                    break;
                }

                if (bones != null && !(range.bone() >= 0 && range.bone() < bones.length && bones[range.bone()]))
                {
                    continue;
                }

                /* The bones the body is restricted to at this moment (the limbs with the same color effects, a Limb layer of the glint, the limbs the camera is inside of) */
                if (active != null && !(range.bone() >= 0 && range.bone() < active.length && active[range.bone()]))
                {
                    continue;
                }

                boolean known = range.bone() >= 0 && range.bone() < armature.size();
                float alpha = a * (known ? armature.get(range.bone()).alpha : 1F);

                if (alpha <= 0F)
                {
                    continue;
                }

                String bone = known ? armature.get(range.bone()).name : null;
                Link texture = images == null ? null : images.textureOf(bone);

                if (count > 0 && first + count == range.first() && runAlpha == alpha && Objects.equals(runTexture, texture))
                {
                    count += range.count();

                    continue;
                }

                if (count > 0)
                {
                    this.drawRun(program, shell, stack, images, runBone, r, g, b, runAlpha, light, overlay, first, count);
                }

                first = range.first();
                count = range.count();
                runAlpha = alpha;
                runTexture = texture;
                runBone = bone;
            }

            if (count > 0)
            {
                this.drawRun(program, shell, stack, images, runBone, r, g, b, runAlpha, light, overlay, first, count);
            }
        }
        finally
        {
            if (images != null)
            {
                images.restore();
            }

            if (byUv)
            {
                shell.vao.clearVertexUv();
            }
            else if (faces != null || painted != null)
            {
                shell.vao.clearFaceColors();
            }

            GL11.glCullFace(cull);
        }
    }

    private void drawRun(ShaderProgram program, Shell shell, MatrixStack stack, BoneImages images, String bone, float r, float g, float b, float alpha, int light, int overlay, int first, int count)
    {
        if (images != null)
        {
            images.bind(bone);
        }

        ModelVAORenderer.renderRange(program, shell.vao, stack, r, g, b, alpha, light, overlay, first, count);
    }

    /**
     * The image each bone of the hull is drawn with. The slots that hold the texture of the form (the first one, where the program of the outline or of
     * a pack reads the image it cuts and paints by, or its silhouette; the second one, the mask of the glint) get the texture of the bone instead, and
     * only those: a slot that holds anything else (the pattern of the glint, a white image, a gradient) is left as it is.
     */
    private static final class BoneImages
    {
        private final Map<String, Link> textures;
        private final int[] original = {RenderSystem.getShaderTexture(0), RenderSystem.getShaderTexture(1)};
        private final int base;
        private final int silhouette;
        private String bound;

        private BoneImages(Map<String, Link> textures, Link base)
        {
            this.textures = textures;
            this.base = BBSModClient.getTextures().getTexture(base).id;
            this.silhouette = OutlineSilhouette.of(base);
        }

        /** @return the images, or {@code null} when no bone has a texture of its own or the texture of the form is not known */
        static BoneImages of(Map<String, Link> textures, Link base)
        {
            if (textures.isEmpty() || base == null || BBSModClient.getTextures().getTexture(base) == null)
            {
                return null;
            }

            return new BoneImages(textures, base);
        }

        /** @return the texture of its own a bone has, or {@code null} */
        Link textureOf(String bone)
        {
            return bone == null ? null : this.textures.get(bone);
        }

        void bind(String bone)
        {
            if (Objects.equals(bone, this.bound))
            {
                return;
            }

            this.bound = bone;

            Link texture = bone == null ? null : this.textures.get(bone);
            Texture image = texture == null ? null : BBSModClient.getTextures().getTexture(texture);

            if (image == null)
            {
                this.restore();

                return;
            }

            if (this.original[0] == this.base)
            {
                RenderSystem.setShaderTexture(0, image.id);
            }
            else if (this.silhouette != 0 && this.original[0] == this.silhouette)
            {
                RenderSystem.setShaderTexture(0, OutlineSilhouette.of(texture));
            }

            if (this.original[1] == this.base)
            {
                RenderSystem.setShaderTexture(1, image.id);
            }
        }

        void restore()
        {
            RenderSystem.setShaderTexture(0, this.original[0]);
            RenderSystem.setShaderTexture(1, this.original[1]);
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
            this.miter.directions(this.positions, this.directions, this.backDirections);
            this.miter.walls(this.positions, this.directions, this.wallCorners, this.wallInward);
            this.light();
        }

        int key = Math.round(width * STEP);
        Shell shell = this.shells.get(key);

        if (shell == null)
        {
            shell = new Shell(this.create(), this.total);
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
        ModelVAO vao = new ModelVAO(new ModelVAOData(this.restPositions.clone(), this.restNormals.clone(), new float[this.total * 4], this.restTexCoords.clone()));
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

    /** The normals that point into the mesh, for the light: the same for every width, made once for each pose. */
    private void light()
    {
        for (int i = 0; i < this.count; i++)
        {
            float x = this.normals[i * 3];
            float y = this.normals[i * 3 + 1];
            float z = this.normals[i * 3 + 2];
            float length = (float) Math.sqrt(x * x + y * y + z * z);
            float scale = length > 1.0E-6F ? 1F / length : 0F;

            this.inward[i * 3] = -x * scale;
            this.inward[i * 3 + 1] = -y * scale;
            this.inward[i * 3 + 2] = -z * scale;
        }

        int[] backs = this.miter.backs();

        for (int i = 0; i < backs.length; i++)
        {
            for (int c = 0; c < 3; c++)
            {
                int source = backs[i] * 3 + BACK_ORDER[c];
                int to = this.count + i * 3 + c;

                this.inward[to * 3] = -this.inward[source * 3];
                this.inward[to * 3 + 1] = -this.inward[source * 3 + 1];
                this.inward[to * 3 + 2] = -this.inward[source * 3 + 2];
            }
        }

        /* The walls: the normal across the wall, into the mesh */
        int base = this.count + backs.length * 3;

        for (int i = 0; i < this.wallSource.length; i++)
        {
            this.inward[(base + i) * 3] = this.wallInward[i / 6 * 3];
            this.inward[(base + i) * 3 + 1] = this.wallInward[i / 6 * 3 + 1];
            this.inward[(base + i) * 3 + 2] = this.wallInward[i / 6 * 3 + 2];
        }
    }

    /**
     * Pushes every vertex out by a distance in blocks, along the direction that keeps it at that distance from the faces it touches (see
     * {@link OutlineBobjMiter}); the copies of the sheets with an open edge go the other way across their plane.
     */
    private void fill(Shell shell, float distance)
    {
        float[] extruded = this.extruded;

        for (int i = 0; i < this.count * 3; i++)
        {
            extruded[i] = this.positions[i] + this.directions[i] * distance;
        }

        int[] backs = this.miter.backs();

        for (int i = 0; i < backs.length; i++)
        {
            for (int c = 0; c < 3; c++)
            {
                int source = backs[i] * 3 + BACK_ORDER[c];
                int to = this.count + i * 3 + c;

                for (int axis = 0; axis < 3; axis++)
                {
                    extruded[to * 3 + axis] = this.positions[source * 3 + axis] + this.backDirections[(i * 3 + c) * 3 + axis] * distance;
                }
            }
        }

        /* The walls: each corner is the vertex of its edge pushed by the push of the corner (the top by the push of the face, the bottom by the same with the part across it reversed) */
        int base = this.count + backs.length * 3;

        for (int i = 0; i < this.wallSource.length; i++)
        {
            for (int axis = 0; axis < 3; axis++)
            {
                extruded[(base + i) * 3 + axis] = this.positions[this.wallSource[i] * 3 + axis] + this.wallCorners[this.wallCorner[i] * 3 + axis] * distance;
            }
        }

        System.arraycopy(extruded, 0, shell.positions, 0, extruded.length);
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
