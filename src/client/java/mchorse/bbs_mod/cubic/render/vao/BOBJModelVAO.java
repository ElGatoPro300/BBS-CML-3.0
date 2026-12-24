package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.bobj.BOBJSkinning;
import mchorse.bbs_mod.bobj.BOBJVertexAlpha;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.pbr.render.FormPbrBinder;
import mchorse.bbs_mod.forms.renderers.outline.OutlineCubeMarking;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.modifiers.material.MaterialCulling;
import mchorse.bbs_mod.modifiers.material.MaterialTable;
import mchorse.bbs_mod.modifiers.pbr.PbrValues;
import mchorse.bbs_mod.rendering.soft.SoftInside;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.pose.BoneTextureRanges;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class BOBJModelVAO
{
    public BOBJLoader.CompiledData data;
    public BOBJArmature armature;

    private List<BoneTextureRanges.Range> textureRanges;
    private int count;

    private float[] tmpVertices;
    private float[] tmpNormals;
    private final BOBJSkinning skinning;
    /* The bone index of every vertex as UV2 for bone picking; built on first use */
    private int[] pickingLight;
    /* The packed vertices kept on the GPU ; the version goes up when the skinning or the alphas write into their arrays */
    private RetainedModelMesh retained;
    private int retainedVersion;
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

    /* The bones a draw is restricted to (the back faces a camera inside them sees), and the rest-pose box of every bone */
    private boolean[] boneFilter;
    private float[] boneBoxes;

    public BOBJModelVAO(BOBJLoader.CompiledData data)
    {
        this.data = data;
        this.armature = this.data.mesh.armature;
        this.skinning = new BOBJSkinning(data.posData, data.normData, data.boneIndexData, data.weightData);

        this.initBuffers();
    }

    /**
     * Initiate buffers. This method is responsible for allocating
     * the arrays the deformed vertices are written to.
     */
    private void initBuffers()
    {
        this.count = this.data.normData.length / 3;
        this.tmpVertices = new float[this.data.posData.length];
        this.tmpNormals = new float[this.data.normData.length];
    }

    /**
     * Clean up resources which were used by this
     */
    public void delete()
    {
        if (this.retained != null)
        {
            this.retained.close();
            this.retained = null;
        }
    }

    /**
     * Update this mesh. This method is responsible for applying
     * matrix transformations to vertices and normals according to its
     * bone owners and these bone influences.
     */
    public void updateMesh(StencilMap stencilMap)
    {
        boolean poseChanged = this.skinning.updatePose(this.armature.matrices);
        boolean updateGeometry = poseChanged || this.geometryDirty || !this.supportsPoseReuse();

        /* The vertices are deformed on the CPU, only when the pose or the source geometry changed. */
        if (updateGeometry)
        {
            this.skinning.deform(this.tmpVertices, this.tmpNormals);
            this.processData(this.tmpVertices, this.tmpNormals);
            this.geometryDirty = false;
            this.retainedVersion++;
        }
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
        this.boneAlphas = BOBJVertexAlpha.boneAlphas(this.armature, this.boneAlphas);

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
            this.retainedVersion++;
        }

        this.vertexAlphaActive = true;

        return BOBJVertexAlpha.gateAlpha(this.lowestAlpha, this.lowestVisibleAlpha);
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
        if (this.boneBoxes == null)
        {
            this.boneBoxes = this.compileBoneBoxes();
        }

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

            if (SoftInside.contains(local.x, local.y, local.z, this.boneBoxes, bone * 6, 0.02F))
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
            int dominant = -1;
            float best = 0F;

            for (int slot = vertex * BOBJVertexAlpha.SLOTS; slot < vertex * BOBJVertexAlpha.SLOTS + BOBJVertexAlpha.SLOTS; slot++)
            {
                if (this.data.weightData[slot] > best)
                {
                    best = this.data.weightData[slot];
                    dominant = this.data.boneIndexData[slot];
                }
            }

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

    protected void invalidateGeometry()
    {
        this.geometryDirty = true;
    }

    protected void processData(float[] newVertices, float[] newNormals)
    {}

    public void render(RenderPipeline shader, PoseStack stack, float r, float g, float b, float a, StencilMap stencilMap, int light, int overlay)
    {
        this.render(shader, stack, r, g, b, a, stencilMap, light, overlay, Map.of());
    }

    public void render(RenderPipeline shader, PoseStack stack, float r, float g, float b, float a, StencilMap stencilMap, int light, int overlay, Map<String, Link> textures)
    {
        this.render(shader, stack, r, g, b, a, stencilMap, light, overlay, textures, MaterialDrawSettings.defaults());
    }

    public void render(RenderPipeline shader, PoseStack stack, float r, float g, float b, float a, StencilMap stencilMap, int light, int overlay, Map<String, Link> textures, MaterialDrawSettings materials)
    {
        this.updateVertexAlpha();

        RenderPipeline pipeline = ModelVAORenderer.resolveEntityPipeline(shader);
        Matrix4f modelView = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose());
        /* Picking gives every vertex the index of its bone as UV2 */
        int[] pickingLight = stencilMap != null && stencilMap.increment ? this.getPickingLight() : null;
        float[] alphas = this.vertexAlphaActive && !this.solidAlpha ? this.vertexAlphas : null;
        RenderPearlModelMesh.MeshArrays arrays = new RenderPearlModelMesh.MeshArrays(this.tmpVertices, this.tmpNormals, this.data.texData, null, alphas, pickingLight);
        Draw draw = new Draw(pipeline, modelView, arrays, materials, ModelVAORenderer.getTexture(), r, g, b, a, stencilMap == null ? light : 0, overlay);

        try (ShaderDrawScope scope = new ShaderDrawScope(pipeline, modelView))
        {
            ModelVAORenderer.setupUniforms(stack);
            this.drawBones(draw, textures);
        }
    }

    private void drawBones(Draw draw, Map<String, Link> textures)
    {
        MaterialTable table = draw.materials == null ? null : draw.materials.table();
        boolean perBonePbr = table != null && table.hasPerLimbOrMaterialEntries() && BBSRendering.isIrisShadersEnabled();
        boolean perBoneCulling = table != null && table.hasCulling();

        /* The program of the glint may not read the color of the vertices, so the alpha of the bones cannot reach it: each run of a bone is drawn with the strength faded by the alpha of the bone */
        boolean fading = GlintModelPass.isDrawingLayer() && this.vertexAlphaActive && !this.solidAlpha && this.boneAlphas != null;

        /* An outline around every cube draws each bone with its own mark */
        boolean marking = OutlineCubeMarking.active();

        if (textures.isEmpty() && this.boneFilter == null && !perBonePbr && !perBoneCulling && !fading && !marking)
        {
            this.drawTriangles(draw, draw.pipeline, 0, this.count);

            return;
        }

        if (this.textureRanges == null)
        {
            this.textureRanges = BoneTextureRanges.compile(this.data.boneIndexData, this.data.weightData);
        }

        try
        {
            Run active = null;
            int first = 0;
            int count = 0;

            for (BoneTextureRanges.Range range : this.textureRanges)
            {
                Run run = null;

                /* A range of a bone the draw is not restricted to ends the run in progress */
                if (this.drawsBone(range.bone()))
                {
                    String bone = range.bone() >= 0 && range.bone() < this.armature.orderedBones.size() ? this.armature.orderedBones.get(range.bone()).name : "";
                    PbrValues pbr = perBonePbr ? table.resolve("", bone) : PbrValues.EMPTY;
                    MaterialCulling culling = perBoneCulling ? table.resolveCulling("", bone) : MaterialCulling.MODEL;
                    float alpha = fading && range.bone() >= 0 && range.bone() < this.boneAlphas.length ? this.boneAlphas[range.bone()] : 1F;

                    run = new Run(bone.isEmpty() ? null : textures.get(bone), pbr, culling, bone, alpha);
                }

                if (count > 0 && (!active.draws(run) || marking && !active.bone.equals(run.bone)))
                {
                    this.drawRun(draw, active, first, count);
                    count = 0;
                }

                if (run == null)
                {
                    continue;
                }

                if (count == 0)
                {
                    first = range.first();
                    active = run;
                }

                count += range.count();
            }

            if (count > 0)
            {
                this.drawRun(draw, active, first, count);
            }
        }
        finally
        {
            ModelVAORenderer.bindTexture(draw.texture);
        }
    }

    private void drawRun(Draw draw, Run run, int first, int count)
    {
        this.bindTexture(draw, run);
        OutlineCubeMarking.bone(this.armature, run.bone);

        /* The face culling of the Material modifier holds only for the draw of this run of bones */
        boolean previousCulling = GlState.isCullEnabled();
        boolean culling = run.culling == MaterialCulling.MODEL ? previousCulling : run.culling.resolve(previousCulling && draw.pipeline.isCull());

        setCulling(culling);

        try
        {
            GlintModelPass.fadedByLimb(run.alpha, () -> this.drawTriangles(draw, culling ? draw.pipeline : PipelineVariants.doubleSided(draw.pipeline), first, count));
        }
        finally
        {
            setCulling(previousCulling);
        }
    }

    private static void setCulling(boolean enabled)
    {
        if (enabled)
        {
            GlState._enableCull();
        }
        else
        {
            GlState._disableCull();
        }
    }

    private void bindTexture(Draw draw, Run run)
    {
        MaterialDrawSettings materials = draw.materials;
        Link resolved = run.texture != null || materials == null ? run.texture : materials.baseTexture();

        if (resolved != null && !run.pbr.isNeutral())
        {
            FormPbrBinder.bindResolved(resolved, run.pbr, materials.tableOwner(), "|" + run.bone);
        }
        else if (run.texture == null)
        {
            ModelVAORenderer.bindTexture(draw.texture);
        }
        else if (materials != null && materials.table() != null)
        {
            FormPbrBinder.bindTexture(run.texture, materials.table(), materials.tableOwner(), "", run.bone);
        }
        else
        {
            BBSModClient.getTextures().bindTexture(run.texture);
        }
    }

    private void drawTriangles(Draw draw, RenderPipeline pipeline, int first, int count)
    {
        RenderPearlModelMesh.drawTriangles(draw.arrays, this.retainedMesh(), this.retainedVersion, DefaultVertexFormat.ENTITY, pipeline, draw.modelView,
            draw.r, draw.g, draw.b, draw.a, draw.light, draw.overlay, first, count);
    }

    private RetainedModelMesh retainedMesh()
    {
        if (this.retained == null)
        {
            this.retained = new RetainedModelMesh();
        }

        return this.retained;
    }

    private int[] getPickingLight()
    {
        if (this.pickingLight == null)
        {
            this.pickingLight = this.skinning.createPickingData();
        }

        return this.pickingLight;
    }

    private boolean drawsBone(int bone)
    {
        return this.boneFilter == null || bone >= 0 && bone < this.boneFilter.length && this.boneFilter[bone];
    }

    /** What every run of bones of one draw shares. */
    private record Draw(RenderPipeline pipeline, Matrix4f modelView, RenderPearlModelMesh.MeshArrays arrays, MaterialDrawSettings materials, int texture, float r, float g, float b, float a, int light, int overlay)
    {}

    /** What the bones that go in the same draw have in common; the name of the bone is the one of the first. */
    private record Run(Link texture, PbrValues pbr, MaterialCulling culling, String bone, float alpha)
    {
        private boolean draws(Run other)
        {
            return other != null && Objects.equals(this.texture, other.texture) && Objects.equals(this.pbr, other.pbr) && this.culling == other.culling && this.alpha == other.alpha;
        }
    }
}
