package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.bobj.BOBJSkinning;
import mchorse.bbs_mod.bobj.BOBJVertexAlpha;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.render.OuterLayerPasses;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.pbr.render.FormPbrBinder;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.OutlineCubeMarking;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.tween.PaintedFaces;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.DeformedMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedCut;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedMesh;
import mchorse.bbs_mod.modifiers.material.MaterialCulling;
import mchorse.bbs_mod.modifiers.material.MaterialTable;
import mchorse.bbs_mod.modifiers.pbr.PbrValues;
import mchorse.bbs_mod.rendering.soft.SoftInside;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.AABB;
import mchorse.bbs_mod.utils.iris.IrisVertexAttributes;
import mchorse.bbs_mod.utils.pose.BoneTextureRanges;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

public class BOBJModelVAO
{
    public BOBJLoader.CompiledData data;
    public BOBJArmature armature;

    /** The vertices of the file. */
    private final int count;
    private final BOBJMeshBuffers whole = new BOBJMeshBuffers();
    /** The ones of the mesh with its faces cut, made the first time a geometry modifier cuts them, and the cut they have. */
    private BOBJMeshBuffers pieces;
    private SkinnedCut piecesCut;
    /** The ones that have the pose there is now, and how its faces are cut, or {@code null} when they are not. */
    private BOBJMeshBuffers drawn = this.whole;
    private SkinnedCut cut;
    private List<BoneTextureRanges.Range> wholeRanges;
    private List<BoneTextureRanges.Range> pieceRanges;

    private final float[] tmpVertices;
    private final float[] tmpNormals;
    private final BOBJSkinning skinning;
    /** The mesh for the geometry modifiers that move its points, made the first time one does, and what they did to the one that is there now. */
    private SkinnedMesh skin;
    private GeometryKey deformKey;
    /** What they left, with nothing left out, while the mesh has the pose it was made for; {@code null} when they did nothing to its points. */
    private SkinnedMesh.Shape moved;
    private boolean tangentsValid;
    private BOBJGpuSkinning gpuSkinning;
    private boolean gpuAttempted;
    private boolean geometryOnGPU;
    private boolean geometryDirty = true;

    /* Per-vertex alpha: the alpha of the bones reaches the vertices through their weights, see BOBJVertexAlpha */
    private float[] boneAlphas;
    private float[] lastBoneAlphas;
    private float[] vertexAlphas;
    private float lowestAlpha = 1F;
    private float lowestVisibleAlpha = 1F;
    private boolean vertexAlphaActive;
    /** Whether every vertex has no opacity (the alphas of the bones that deform them), as of the last update. */
    private boolean everyVertexHidden;
    /** Whether the next draws ignore the alpha of the bones (the silhouette of a body that is hidden). */
    private boolean solidAlpha;
    /** How many times the alphas of the vertices changed. */
    private int alphaVersion;

    /* The bones a draw is restricted to (the back faces a camera inside them sees), and the rest-pose box of every bone */
    private boolean[] boneFilter;
    private float[] boneBoxes;
    private final Map<Integer, PaintedFaces> paintedFaces = new HashMap<>();
    /* The vertices the pass that is running draws */
    private int passFirst;
    private int passEnd;

    public BOBJModelVAO(BOBJLoader.CompiledData data)
    {
        this.data = data;
        this.armature = this.data.mesh.armature;
        this.skinning = new BOBJSkinning(data.posData, data.normData, data.boneIndexData, data.weightData);

        this.count = data.normData.length / 3;
        this.tmpVertices = new float[data.posData.length];
        this.tmpNormals = new float[data.normData.length];
        this.whole.fill(data.texData, this.skinning.createPickingData());
        this.whole.uploadPose(data.posData, data.normData);
    }

    /**
     * The rest-pose positions of the mesh, projected on the plane of the dominant axis of their normals, as UV: all the limbs share
     * the space of the armature, so the pattern is one mask over them, attached to the mesh (it does not follow the pose).
     */
    private void uploadFormUv()
    {
        if (!this.drawn.hasFormUv())
        {
            float[] uvs = ModelVAOData.formUv(this.data.posData, this.data.normData, true);

            this.drawn.uploadFormUv(this.cut == null ? uvs : this.cut.mix(uvs, 2));
        }
    }

    public void delete()
    {
        if (this.gpuSkinning != null)
        {
            this.gpuSkinning.delete();
        }

        if (this.pieces != null)
        {
            this.pieces.delete();
        }

        this.whole.delete();
    }

    /**
     * Update this mesh. This method is responsible for applying
     * matrix transformations to vertices and normals according to its
     * bone owners and these bone influences.
     */
    public void updateMesh(StencilMap stencilMap)
    {
        Matrix4f[] shapes = this.armature.shapes();
        BoneDeform[] deforms = this.armature.deforms();
        GeometryKey deformKey = SkinnedMesh.key(deforms);
        boolean poseChanged = this.skinning.updatePose(this.armature.matrices, shapes) | !Objects.equals(this.deformKey, deformKey);
        boolean needsTangents = BBSRendering.isIrisShadersEnabled();
        /* The triangles that are left out have no tangents: they are only worked out while the mesh is whole */
        boolean updateGeometry = poseChanged || this.geometryDirty || !this.supportsPoseReuse() || needsTangents && (this.geometryOnGPU || deforms != null && !this.tangentsValid);

        this.deformKey = deformKey;

        /* Small meshes and custom deformation hooks remain cheaper/safer on the CPU. */
        if (!needsTangents && this.supportsGpuSkinning() && this.count >= 2048 && !this.gpuAttempted)
        {
            this.gpuAttempted = true;
            this.gpuSkinning = BOBJGpuSkinning.create(this.data, this.armature.matrices.length);
        }

        /* The shader turns the normals with the matrix of the points, which is not enough for a bone that is stretched */
        if (updateGeometry && !needsTangents && this.gpuSkinning != null && shapes == null && deforms == null)
        {
            this.gpuSkinning.deform(this.armature.matrices, this.whole.positions(), this.whole.normals());
            this.drawn = this.whole;
            this.cut = null;
            this.moved = null;
            this.geometryOnGPU = true;
            this.geometryDirty = false;
            this.tangentsValid = false;

            return;
        }

        if (!updateGeometry && (!needsTangents || this.tangentsValid))
        {
            return;
        }

        if (updateGeometry)
        {
            this.skinning.deform(this.tmpVertices, this.tmpNormals);
            this.processData(this.tmpVertices, this.tmpNormals);
            this.geometryOnGPU = false;
            this.tangentsValid = false;
        }

        SkinnedMesh.Shape shape = deforms == null || !updateGeometry ? new SkinnedMesh.Shape(this.tmpVertices, this.tmpNormals, null, null, null) : this.deform(this.skin(), deforms, shapes, this.tmpVertices, this.tmpNormals);

        if (updateGeometry)
        {
            this.use(shape.cut());
        }

        if (needsTangents && !this.tangentsValid)
        {
            this.drawn.uploadTangents(shape.positions(), shape.normals());
            this.tangentsValid = true;
        }

        if (updateGeometry)
        {
            this.moved = shape.posed() == null && shape.kept() == null ? null : shape;

            if (shape.kept() != null)
            {
                this.moved = new SkinnedMesh.Shape(shape.positions().clone(), shape.normals(), shape.kept(), shape.cut(), shape.posed());

                SkinnedMesh.leaveOut(shape.kept(), shape.positions());
            }

            this.drawn.uploadPose(shape.positions(), shape.normals());
            this.geometryDirty = false;
        }
    }

    /** @return the faces of a bone as they were drawn, a copy, or {@code null} when nothing moved them, or what is there now is not the pose of the armature: the draw waits, or was another one */
    public DeformedMesh facesOf(int bone)
    {
        BoneDeform[] deforms = this.armature.deforms();

        if (this.moved == null || this.geometryDirty || deforms == null || !this.skinning.isPosed(this.armature.matrices) || !Objects.equals(this.deformKey, SkinnedMesh.key(deforms)))
        {
            return null;
        }

        return this.skin().facesOf(bone, this.moved);
    }

    /** Draws from now on the mesh with its faces cut, or the one of the file for {@code null}. */
    private void use(SkinnedCut cut)
    {
        this.cut = cut;
        this.drawn = this.whole;

        if (cut == null)
        {
            return;
        }

        this.pieces = this.pieces == null ? new BOBJMeshBuffers() : this.pieces;
        this.drawn = this.pieces;

        if (this.piecesCut != cut)
        {
            int[] picking = this.skinning.createPickingData();
            int[] nearest = cut.nearest();
            int[] picked = new int[nearest.length * 2];

            for (int i = 0; i < picked.length; i++)
            {
                picked[i] = picking[nearest[i / 2] * 2 + i % 2];
            }

            this.pieces.fill(cut.mix(this.data.texData, 2), picked);
            this.piecesCut = cut;
            this.pieceRanges = null;
        }
    }

    private List<BoneTextureRanges.Range> ranges()
    {
        if (this.wholeRanges == null)
        {
            this.wholeRanges = BoneTextureRanges.compile(this.data.boneIndexData, this.data.weightData);
        }

        if (this.cut == null)
        {
            return this.wholeRanges;
        }

        if (this.pieceRanges == null)
        {
            this.pieceRanges = BoneTextureRanges.cut(this.wholeRanges, this.cut::first);
        }

        return this.pieceRanges;
    }

    /** Draws with other texture coordinates, made of a copy of the ones the mesh has now. */
    protected void withTexCoords(UnaryOperator<float[]> change, Runnable draw)
    {
        this.drawn.withTexCoords(change.apply(this.drawn.uvs().clone()), draw);
    }

    private SkinnedMesh skin()
    {
        if (this.skin == null)
        {
            this.skin = this.createSkin(this.bindNormals());
        }

        return this.skin;
    }

    /** @param normals the ones the geometry modifiers turn: something that is drawn over the mesh has its own, and is cut as the mesh is */
    public SkinnedMesh createSkin(float[] normals)
    {
        return new SkinnedMesh(this.bindPositions(), this.bindNormals(), normals, this.data.texData, this.data.boneIndexData, this.data.weightData, this.placedPositions(), this.units());
    }

    /** Does what the geometry modifiers do to the points of a mesh made with {@link #createSkin}. */
    public SkinnedMesh.Shape deform(SkinnedMesh skin, BoneDeform[] deforms, Matrix4f[] shapes, float[] positions, float[] normals)
    {
        return skin.deform(deforms, shapes, positions, normals, this.facesToCut());
    }

    /** How many faces are cut in all that is drawn with this mesh, see {@link SkinnedMesh#facesToCut}. */
    protected int facesToCut()
    {
        return this.skin().facesToCut();
    }

    /** The vertices as they are drawn when the model has no pose, in blocks. */
    protected float[] placedPositions()
    {
        return this.bindPositions();
    }

    /** How big a unit of the mesh is in blocks with no pose, by the index of the bone, or {@code null} when it is a block. */
    protected float[] units()
    {
        return null;
    }

    public final float unitOf(int bone)
    {
        float[] units = this.units();

        return units == null || bone < 0 || bone >= units.length ? 1F : units[bone];
    }

    /** The mesh of the file, whatever is written over it afterwards. */
    protected float[] bindPositions()
    {
        return this.data.posData;
    }

    protected float[] bindNormals()
    {
        return this.data.normData;
    }

    /**
     * Reads the alpha of the bones of the armature (the pose it has now) and updates the alpha of the vertices, which
     * is only recomputed when a bone alpha changed.
     *
     * @return the alpha the soft gate decides with: 1 when no bone is translucent, otherwise the lowest alpha of the
     *         vertices that are visible, and a translucent value when some vertices are hidden (they must not write depth)
     */
    public float updateVertexAlpha()
    {
        this.boneAlphas = this.readBoneAlphas(this.boneAlphas);

        if (BOBJVertexAlpha.isNeutral(this.boneAlphas))
        {
            this.vertexAlphaActive = false;
            this.everyVertexHidden = false;

            return 1F;
        }

        if (!Arrays.equals(this.boneAlphas, this.lastBoneAlphas))
        {
            if (this.vertexAlphas == null)
            {
                this.vertexAlphas = new float[this.count];
            }

            this.lowestAlpha = BOBJVertexAlpha.fill(this.data.weightData, this.data.boneIndexData, this.boneAlphas, this.vertexAlphas);
            this.lowestVisibleAlpha = BOBJVertexAlpha.lowestVisible(this.vertexAlphas);
            this.everyVertexHidden = this.vertexAlphas.length > 0 && BOBJVertexAlpha.highest(this.vertexAlphas) <= SoftOpacityPolicy.MIN_VISIBLE;
            this.lastBoneAlphas = this.boneAlphas.clone();
            this.alphaVersion += 1;
        }

        this.vertexAlphaActive = true;

        return BOBJVertexAlpha.gateAlpha(this.lowestAlpha, this.lowestVisibleAlpha);
    }

    /** @return the alpha of every bone for this mesh, by bone index; {@code into} is an array to reuse, or {@code null} */
    protected float[] readBoneAlphas(float[] into)
    {
        return BOBJVertexAlpha.boneAlphas(this.armature, into);
    }

    /** @return whether every vertex of the mesh has no opacity by the alphas of the bones, as of the last {@link #updateVertexAlpha} */
    public boolean isEveryVertexHidden()
    {
        return this.everyVertexHidden;
    }

    /** Makes the next draws ignore the alpha of the bones (or stops doing it): a body that is hidden still has its silhouette. */
    public void setSolidAlpha(boolean solid)
    {
        this.solidAlpha = solid;
    }

    public boolean[] getBoneFilter()
    {
        return this.boneFilter;
    }

    /** Restricts the next draws to the vertices of these bones (indexed by bone); {@code null} draws everything. */
    public void setBoneFilter(boolean[] bones)
    {
        this.boneFilter = bones;
    }

    /**
     * @param camera the position of the camera in the space of the armature
     * @return the bones that have the camera inside the box around the vertices they deform (the box of the rest pose,
     *         carried by the bone matrix of the current pose), indexed by bone; {@code null} when there is none
     */
    public boolean[] bonesAround(Vector3f camera)
    {
        float[] boxes = this.boneBoxes();

        this.armature.setupMatrices();

        boolean[] around = null;
        Matrix4f inverse = new Matrix4f();
        Vector3f local = new Vector3f();

        for (int bone = 0; bone < this.armature.matrices.length; bone++)
        {
            Matrix4f matrix = this.armature.matrices[bone];

            if (matrix == null || Math.abs(matrix.determinant()) < 0.00000001F)
            {
                continue;
            }

            inverse.set(matrix).invert().transformPosition(camera, local);

            if (SoftInside.contains(local.x, local.y, local.z, boxes, bone * 6, 0.02F))
            {
                around = around == null ? new boolean[this.armature.matrices.length] : around;
                around[bone] = true;
            }
        }

        return around == null ? null : this.withNeighbors(around);
    }

    /**
     * A limb is usually several bones (an arm, the forearm below it, the hand) and the camera is only inside the box of
     * some of them, so the neighbors count too: from inside a tube, its continuation is made of the vertices of the next
     * bone. The parent and the children of the bones the camera is inside of count, and so does the rest of a chain of
     * bones that has no branch (a bone with one child goes on into it, and back up through a parent whose only child it is),
     * which reaches the hand from the upper arm without spreading from the torso to the whole body.
     */
    private boolean[] withNeighbors(boolean[] around)
    {
        boolean[] bones = around.clone();
        int[] children = new int[around.length];

        for (BOBJBone bone : this.armature.orderedBones)
        {
            if (bone.parentBone != null && bone.index >= 0 && bone.index < around.length && bone.parentBone.index >= 0 && bone.parentBone.index < around.length)
            {
                children[bone.parentBone.index] += 1;
            }
        }

        for (BOBJBone bone : this.armature.orderedBones)
        {
            BOBJBone parent = bone.parentBone;

            if (bone.index < 0 || bone.index >= around.length || parent == null || parent.index < 0 || parent.index >= around.length)
            {
                continue;
            }

            bones[parent.index] |= around[bone.index];
            bones[bone.index] |= around[parent.index];
        }

        boolean changed = true;

        for (int pass = 0; changed && pass < around.length; pass++)
        {
            changed = false;

            for (BOBJBone bone : this.armature.orderedBones)
            {
                BOBJBone parent = bone.parentBone;

                if (bone.index < 0 || bone.index >= around.length || parent == null || parent.index < 0 || parent.index >= around.length || children[parent.index] != 1)
                {
                    continue;
                }

                if (bones[parent.index] != bones[bone.index])
                {
                    bones[parent.index] = true;
                    bones[bone.index] = true;
                    changed = true;
                }
            }
        }

        return bones;
    }

    /** @return the box around the vertices a bone moves more than any other, at rest, or {@code null} for a bone with none */
    public AABB boxOf(int bone)
    {
        float[] boxes = this.boneBoxes();
        int box = bone * 6;

        return box + 6 > boxes.length || boxes[box] > boxes[box + 3] ? null
            : AABB.fromTwoPoints(boxes[box], boxes[box + 1], boxes[box + 2], boxes[box + 3], boxes[box + 4], boxes[box + 5]);
    }

    /** @return the bone that moves a vertex the most, or -1 */
    private int mainBone(int vertex)
    {
        int main = -1;
        float best = 0F;

        for (int slot = vertex * BOBJVertexAlpha.SLOTS; slot < vertex * BOBJVertexAlpha.SLOTS + BOBJVertexAlpha.SLOTS; slot++)
        {
            if (this.data.weightData[slot] > best)
            {
                best = this.data.weightData[slot];
                main = this.data.boneIndexData[slot];
            }
        }

        return main;
    }

    /** @return the faces of the mesh that go with a bone, at rest, with where they are on their image: always the same ones */
    public PaintedFaces getPaintedFaces(int bone)
    {
        return this.paintedFaces.computeIfAbsent(bone, (key) ->
        {
            int[] corners = IntStream.range(0, this.count / 3).filter((face) -> this.mainBone(face * 3) == key).flatMap((face) -> IntStream.range(face * 3, face * 3 + 3)).toArray();
            float[] positions = new float[corners.length * 3];
            float[] uvs = new float[corners.length * 2];

            for (int i = 0; i < corners.length; i++)
            {
                System.arraycopy(this.data.posData, corners[i] * 3, positions, i * 3, 3);
                System.arraycopy(this.data.texData, corners[i] * 2, uvs, i * 2, 2);
            }

            return new PaintedFaces(positions, uvs);
        });
    }

    private float[] boneBoxes()
    {
        if (this.boneBoxes == null)
        {
            this.boneBoxes = this.compileBoneBoxes();
        }

        return this.boneBoxes;
    }

    /** The box around the rest-pose vertices of every bone, counting each vertex for the bone with the most weight on it. */
    private float[] compileBoneBoxes()
    {
        int bones = this.armature.matrices.length;
        float[] boxes = new float[bones * 6];

        for (int bone = 0; bone < bones; bone++)
        {
            for (int axis = 0; axis < 3; axis++)
            {
                boxes[bone * 6 + axis] = Float.MAX_VALUE;
                boxes[bone * 6 + 3 + axis] = -Float.MAX_VALUE;
            }
        }

        for (int vertex = 0; vertex < this.count; vertex++)
        {
            int dominant = this.mainBone(vertex);

            if (dominant < 0 || dominant >= bones)
            {
                continue;
            }

            for (int axis = 0; axis < 3; axis++)
            {
                float value = this.data.posData[vertex * 3 + axis];

                boxes[dominant * 6 + axis] = Math.min(boxes[dominant * 6 + axis], value);
                boxes[dominant * 6 + 3 + axis] = Math.max(boxes[dominant * 6 + 3 + axis], value);
            }
        }

        return boxes;
    }

    /** Extra deformation hooks may depend on state outside the armature matrices. */
    protected boolean supportsPoseReuse()
    {
        return this.getClass() == BOBJModelVAO.class;
    }

    protected boolean supportsGpuSkinning()
    {
        return this.getClass() == BOBJModelVAO.class;
    }

    protected void invalidateGeometry()
    {
        this.geometryDirty = true;
    }

    protected void processData(float[] newVertices, float[] newNormals)
    {}

    public void render(ShaderProgram shader, MatrixStack stack, float r, float g, float b, float a, StencilMap stencilMap, int light, int overlay)
    {
        this.render(shader, stack, r, g, b, a, stencilMap, light, overlay, Map.of());
    }

    public void render(ShaderProgram shader, MatrixStack stack, float r, float g, float b, float a, StencilMap stencilMap, int light, int overlay, Map<String, Link> textures)
    {
        this.render(shader, stack, r, g, b, a, stencilMap, light, overlay, textures, MaterialDrawSettings.defaults());
    }

    public void render(ShaderProgram shader, MatrixStack stack, float r, float g, float b, float a, StencilMap stencilMap, int light, int overlay, Map<String, Link> textures, MaterialDrawSettings materials)
    {
        boolean hasShaders = BBSRendering.isIrisShadersEnabled();
        boolean bonePicking = stencilMap != null && stencilMap.increment;

        /* Picking derives IDs from UV2, while vertex alpha still masks hidden geometry. */
        this.updateVertexAlpha();

        /* A program that takes position and texture only (the glint) reads the texture at the slot of the color */
        boolean positionTexture = BBSShaders.isPositionTextureProgram(shader);
        /* Picking keeps the per-vertex alpha (it masks hidden geometry); only the glint program has no color slot */
        boolean perVertexColor = this.vertexAlphaActive && !this.solidAlpha && !positionTexture;

        if (perVertexColor)
        {
            if (!this.drawn.hasColors(r, g, b, a, this.alphaVersion))
            {
                this.drawn.uploadColors(r, g, b, a, this.cut == null ? this.vertexAlphas : this.cut.mix(this.vertexAlphas, 1), this.alphaVersion);
            }
        }
        else
        {
            GL30.glVertexAttrib4f(Attributes.COLOR, r, g, b, a);
        }

        GL30.glVertexAttribI2i(Attributes.OVERLAY_UV, overlay & '\uffff', overlay >> 16 & '\uffff');
        GL30.glVertexAttribI2i(Attributes.LIGHTMAP_UV, stencilMap == null ? light & '\uffff' : 0, stencilMap == null ? light >> 16 & '\uffff' : 0);

        int original = ModelVAORenderer.getTexture();
        try (ShaderDrawScope scope = new ShaderDrawScope(shader,
            new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.peek().getPositionMatrix())))
        {
            ModelVAORenderer.setupUniforms(stack, shader);

            GL30.glBindVertexArray(this.drawn.vao());

            int previousArrayBuffer = GL15.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

            if (positionTexture)
            {
                if (GlintModelPass.isFormUv())
                {
                    this.uploadFormUv();
                }

                this.drawn.texCoordsAsColor(GlintModelPass.isFormUv());
                GL30.glEnableVertexAttribArray(Attributes.COLOR);
            }

            GL30.glEnableVertexAttribArray(Attributes.POSITION);
            GL30.glEnableVertexAttribArray(Attributes.TEXTURE_UV);
            GL30.glEnableVertexAttribArray(Attributes.NORMAL);

            if (perVertexColor) GL30.glEnableVertexAttribArray(Attributes.COLOR);

            if (bonePicking) GL30.glEnableVertexAttribArray(Attributes.LIGHTMAP_UV);
            if (hasShaders) GL30.glEnableVertexAttribArray(IrisVertexAttributes.TANGENTS);
            if (hasShaders) GL30.glEnableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);

            boolean layered = stencilMap == null && !GlintModelPass.isDrawingLayer() && !GlintModelPass.isDrawing(() -> shader) && !OutlineCubeMarking.active();

            this.drawLayers(shader, stack, scope, textures, materials, original, layered);

            GL30.glDisableVertexAttribArray(Attributes.POSITION);
            GL30.glDisableVertexAttribArray(Attributes.TEXTURE_UV);
            GL30.glDisableVertexAttribArray(Attributes.NORMAL);

            if (perVertexColor || positionTexture) GL30.glDisableVertexAttribArray(Attributes.COLOR);

            if (positionTexture)
            {
                this.drawn.colorsAsColor();
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
            }

            if (bonePicking) GL30.glDisableVertexAttribArray(Attributes.LIGHTMAP_UV);
            if (hasShaders) GL30.glDisableVertexAttribArray(IrisVertexAttributes.TANGENTS);
            if (hasShaders) GL30.glDisableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);
        }
    }

    /** Draws the outer layer of a player skin after the rest when it can be translucent, see {@link OuterLayerPasses}. */
    private void drawLayers(ShaderProgram shader, MatrixStack stack, ShaderDrawScope scope, Map<String, Link> textures, MaterialDrawSettings materials, int original, boolean layered)
    {
        int total = this.drawn.count();
        int outer = this.data.outerLayer < 0 ? -1 : this.cut == null ? this.data.outerLayer : this.cut.first(this.data.outerLayer / 3) * 3;

        if (!layered || outer < 0 || !OuterLayerPasses.needed(materials, true))
        {
            this.drawPass(shader, stack, scope, textures, materials, original, 0, total);

            return;
        }

        OuterLayerPasses.run(stack, () -> this.drawPass(shader, stack, scope, textures, materials, original, 0, outer), () -> this.drawPass(shader, stack, scope, textures, materials, original, outer, total));
    }

    private void drawPass(ShaderProgram shader, MatrixStack stack, ShaderDrawScope scope, Map<String, Link> textures, MaterialDrawSettings materials, int original, int first, int end)
    {
        this.passFirst = first;
        this.passEnd = end;
        this.drawTextures(shader, stack, scope, textures, materials, original);
    }

    private void drawTextures(ShaderProgram shader, MatrixStack stack, ShaderDrawScope scope, Map<String, Link> textures, MaterialDrawSettings materials, int original)
    {
        MaterialTable table = materials == null ? null : materials.table();
        boolean perBonePbr = table != null && table.hasPerLimbOrMaterialEntries() && BBSRendering.isIrisShadersEnabled();
        boolean perBoneCulling = table != null && table.hasCulling();

        /* The program of the glint has no color slot, so the alpha of the bones cannot reach it per vertex: each run of a bone is drawn with the strength faded by the alpha of the bone */
        boolean fading = GlintModelPass.isDrawingLayer() && this.vertexAlphaActive && !this.solidAlpha && this.boneAlphas != null;

        /* An outline around every cube draws each bone with its own mark */
        boolean marking = OutlineCubeMarking.active();

        if (textures.isEmpty() && this.boneFilter == null && !perBonePbr && !perBoneCulling && !fading && !marking)
        {
            int[] glintBlend = GlintModelPass.beforeDraw();
            GL30.glDrawArrays(GL30.GL_TRIANGLES, this.passFirst, this.passEnd - this.passFirst);
            GlintModelPass.afterDraw(glintBlend);
            return;
        }

        try
        {
            Link active = null;
            PbrValues activePbr = PbrValues.EMPTY;
            MaterialCulling activeCulling = MaterialCulling.MODEL;
            String activeBone = "";
            float activeAlpha = 1F;
            int first = 0;
            int count = 0;
            for (BoneTextureRanges.Range range : this.ranges())
            {
                int rangeFirst = Math.max(range.first(), this.passFirst);
                int rangeCount = Math.min(range.first() + range.count(), this.passEnd) - rangeFirst;

                if (rangeCount <= 0)
                {
                    continue;
                }

                /* A range of a bone the draw is not restricted to ends the run in progress */
                if (!this.drawsBone(range.bone()))
                {
                    if (count > 0) this.drawRange(shader, stack, scope, active, activePbr, activeCulling, activeBone, materials, original, first, count, activeAlpha);
                    count = 0;
                    continue;
                }

                String boneName = range.bone() >= 0 && range.bone() < this.armature.orderedBones.size()
                    ? this.armature.orderedBones.get(range.bone()).name : "";
                Link texture = boneName.isEmpty() ? null : textures.get(boneName);
                PbrValues bonePbr = perBonePbr ? table.resolve("", boneName) : PbrValues.EMPTY;
                MaterialCulling boneCulling = perBoneCulling ? table.resolveCulling("", boneName) : MaterialCulling.MODEL;
                float boneAlpha = fading && range.bone() >= 0 && range.bone() < this.boneAlphas.length ? this.boneAlphas[range.bone()] : 1F;

                if (count > 0 && (!Objects.equals(active, texture) || !Objects.equals(activePbr, bonePbr) || activeCulling != boneCulling || activeAlpha != boneAlpha || marking && !activeBone.equals(boneName)))
                {
                    this.drawRange(shader, stack, scope, active, activePbr, activeCulling, activeBone, materials, original, first, count, activeAlpha);
                    count = 0;
                }
                if (count == 0) first = rangeFirst;
                active = texture;
                activePbr = bonePbr;
                activeCulling = boneCulling;
                activeBone = boneName;
                activeAlpha = boneAlpha;
                count += rangeCount;
            }
            if (count > 0) this.drawRange(shader, stack, scope, active, activePbr, activeCulling, activeBone, materials, original, first, count, activeAlpha);
        }
        finally
        {
            ModelVAORenderer.bindTexture(original);
        }
    }

    private boolean drawsBone(int bone)
    {
        return this.boneFilter == null || bone >= 0 && bone < this.boneFilter.length && this.boneFilter[bone];
    }

    private void drawRange(ShaderProgram shader, MatrixStack stack, ShaderDrawScope scope, Link texture, PbrValues bonePbr, MaterialCulling culling, String boneName, MaterialDrawSettings materials, int original, int first, int count, float alpha)
    {
        /* A glint keeps its pattern: the image of the bone cuts it */
        if (texture != null && GlintModelPass.isDrawing(() -> shader))
        {
            GlintModelPass.withCut(texture, () -> this.drawRange(shader, stack, scope, null, bonePbr, culling, boneName, materials, original, first, count, alpha));

            return;
        }

        Link base = materials == null ? null : materials.baseTexture();
        Link resolved = texture != null ? texture : base;

        if (resolved != null && bonePbr != null && !bonePbr.isNeutral())
        {
            FormPbrBinder.bindResolved(resolved, bonePbr, materials.tableOwner(), "|" + boneName);
        }
        else if (texture == null)
        {
            ShaderDrawScope.setShaderTexture(0, original);
        }
        else if (materials != null && materials.table() != null)
        {
            FormPbrBinder.bindTexture(texture, materials.table(), materials.tableOwner(), "", boneName);
        }
        else
        {
            BBSModClient.getTextures().bindTexture(texture);
        }

        OutlineCubeMarking.bone(this.armature, boneName);
        ModelVAORenderer.setupUniforms(stack, shader);

        boolean previousCulling = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        /* The face culling of the Material modifier holds only for the draw of this run of bones */
        if (culling != MaterialCulling.MODEL)
        {
            if (culling.resolve(previousCulling)) GlStateManager._enableCull();
            else GlStateManager._disableCull();
        }

        GlintModelPass.fadedByLimb(alpha, () ->
        {
            if (GlintModelPass.isDrawingLayer())
            {
                scope.updateModelView(new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.peek().getPositionMatrix()));
            }

            int[] glintBlend = GlintModelPass.beforeDraw();
            try
            {
                GL30.glDrawArrays(GL30.GL_TRIANGLES, first, count);
            }
            finally
            {
                GlintModelPass.afterDraw(glintBlend);
            }
        });

        if (culling != MaterialCulling.MODEL)
        {
            if (previousCulling) GlStateManager._enableCull();
            else GlStateManager._disableCull();
        }

        FramebufferEmission.afterDraw();
    }
}
