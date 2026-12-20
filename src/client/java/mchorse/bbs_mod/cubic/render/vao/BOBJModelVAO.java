package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.bobj.BOBJSkinning;
import mchorse.bbs_mod.bobj.BOBJVertexAlpha;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.pbr.render.FormPbrBinder;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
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
import mchorse.bbs_mod.utils.iris.IrisVertexAttributes;
import mchorse.bbs_mod.utils.pose.BoneTextureRanges;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class BOBJModelVAO
{
    public BOBJLoader.CompiledData data;
    public BOBJArmature armature;

    private List<BoneTextureRanges.Range> textureRanges;
    private int vao;
    private int count;

    /* GL buffers */
    public int vertexBuffer;
    public int normalBuffer;
    public int lightBuffer;
    public int texCoordBuffer;
    public int tangentBuffer;
    private int colorBuffer;
    /* The rest-pose positions as UV (the Form mapping of the glint under a shader pack), uploaded on first use */
    private int formUvBuffer;

    private float[] tmpVertices;
    private float[] tmpNormals;
    private final BOBJSkinning skinning;
    /* The bone index of every vertex as UV2 (the light buffer of OpenGL), for bone picking on non-OpenGL backends; built on first use */
    private int[] pickingLight;
    /* The packed vertices kept on the GPU on the backends without VAOs; the version goes up when the skinning or the alphas write into their arrays */
    private RetainedModelMesh retained;
    private int retainedVersion;
    private boolean tangentsValid;
    private float[] tmpTangents;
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
    private ByteBuffer colorBytes;
    private final float[] lastColor = new float[4];
    private boolean colorValid;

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
     * buffers for the data to be passed to VBOs and also generating the
     * VBOs themselves.
     */
    private void initBuffers()
    {
        this.count = this.data.normData.length / 3;
        this.tmpVertices = new float[this.data.posData.length];
        this.tmpNormals = new float[this.data.normData.length];

        if (!GlState.isOpenGl())
        {
            return;
        }

        int previousVAO = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int previousBuffer = GL15.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        this.vao = GL30.glGenVertexArrays();

        GL30.glBindVertexArray(this.vao);

        this.vertexBuffer = GL30.glGenBuffers();
        this.normalBuffer = GL30.glGenBuffers();
        this.lightBuffer = GL30.glGenBuffers();
        this.texCoordBuffer = GL30.glGenBuffers();
        this.tangentBuffer = GL30.glGenBuffers();

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.vertexBuffer);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, this.data.posData, GL30.GL_DYNAMIC_DRAW);
        GL30.glVertexAttribPointer(Attributes.POSITION, 3, GL30.GL_FLOAT, false, 0, 0);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.normalBuffer);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, this.data.normData, GL30.GL_DYNAMIC_DRAW);
        GL30.glVertexAttribPointer(Attributes.NORMAL, 3, GL30.GL_FLOAT, false, 0, 0);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.lightBuffer);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, this.skinning.createPickingData(), GL30.GL_STATIC_DRAW);
        GL30.glVertexAttribIPointer(Attributes.LIGHTMAP_UV, 2, GL30.GL_INT, 0, 0);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.texCoordBuffer);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, this.data.texData, GL30.GL_STATIC_DRAW);
        GL30.glVertexAttribPointer(Attributes.TEXTURE_UV, 2, GL30.GL_FLOAT, false, 0, 0);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.tangentBuffer);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, (long) this.count * 4 * Float.BYTES, GL30.GL_DYNAMIC_DRAW);
        GL30.glVertexAttribPointer(IrisVertexAttributes.TANGENTS, 4, GL30.GL_FLOAT, false, 0, 0);

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.texCoordBuffer);
        GL30.glVertexAttribPointer(IrisVertexAttributes.MID_TEXTURE_UV, 2, GL30.GL_FLOAT, false, 0, 0);

        /* The color array is only enabled for a draw with translucent bones; otherwise the color is a constant */
        this.colorBuffer = GL30.glGenBuffers();

        GL30.glBindBuffer(GL30.GL_ARRAY_BUFFER, this.colorBuffer);
        GL30.glBufferData(GL30.GL_ARRAY_BUFFER, (long) this.count * 4, GL30.GL_DYNAMIC_DRAW);
        GL30.glVertexAttribPointer(Attributes.COLOR, 4, GL30.GL_UNSIGNED_BYTE, true, 0, 0);

        GL30.glBindVertexArray(previousVAO);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousBuffer);
    }

    /**
     * Clean up resources which were used by this
     */
    /**
     * The rest-pose positions of the mesh, projected on the plane of the dominant axis of their normals, as UV: all the limbs share
     * the space of the armature, so the pattern is one mask over them, attached to the mesh (it does not follow the pose).
     */
    private int formUvBuffer()
    {
        if (this.formUvBuffer == 0)
        {
            this.formUvBuffer = GL30.glGenBuffers();

            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.formUvBuffer);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, ModelVAOData.formUv(this.data.posData, this.data.normData, true), GL15.GL_STATIC_DRAW);
        }

        return this.formUvBuffer;
    }

    public void delete()
    {
        if (!GlState.isOpenGl())
        {
            if (this.retained != null)
            {
                this.retained.close();
                this.retained = null;
            }

            return;
        }

        if (this.formUvBuffer != 0)
        {
            GL15.glDeleteBuffers(this.formUvBuffer);
        }

        if (this.gpuSkinning != null)
        {
            this.gpuSkinning.delete();
        }

        GL30.glDeleteVertexArrays(this.vao);

        GL15.glDeleteBuffers(this.vertexBuffer);
        GL15.glDeleteBuffers(this.normalBuffer);
        GL15.glDeleteBuffers(this.lightBuffer);
        GL15.glDeleteBuffers(this.texCoordBuffer);
        GL15.glDeleteBuffers(this.tangentBuffer);
        GL15.glDeleteBuffers(this.colorBuffer);
    }

    /**
     * Update this mesh. This method is responsible for applying
     * matrix transformations to vertices and normals according to its
     * bone owners and these bone influences.
     */
    public void updateMesh(StencilMap stencilMap)
    {
        boolean poseChanged = this.skinning.updatePose(this.armature.matrices);
        boolean needsTangents = BBSRendering.isIrisShadersEnabled();
        boolean updateGeometry = poseChanged || this.geometryDirty || !this.supportsPoseReuse() || (needsTangents && this.geometryOnGPU);

        /* Small meshes and custom deformation hooks remain cheaper/safer on the CPU. */
        if (!GlState.isOpenGl())
        {
            if (updateGeometry)
            {
                this.skinning.deform(this.tmpVertices, this.tmpNormals);
                this.processData(this.tmpVertices, this.tmpNormals);
                this.geometryOnGPU = false;
                this.tangentsValid = false;
                this.geometryDirty = false;
                this.retainedVersion++;
            }

            return;
        }

        if (!needsTangents && this.supportsGpuSkinning() && this.count >= 2048 && !this.gpuAttempted)
        {
            this.gpuAttempted = true;
            this.gpuSkinning = BOBJGpuSkinning.create(this.data, this.armature.matrices.length);
        }

        if (updateGeometry && !needsTangents && this.gpuSkinning != null)
        {
            this.gpuSkinning.deform(this.armature.matrices, this.vertexBuffer, this.normalBuffer);
            this.geometryOnGPU = true;
            this.geometryDirty = false;
            this.tangentsValid = false;

            return;
        }

        if (!updateGeometry && (!needsTangents || this.tangentsValid))
        {
            return;
        }

        int previousBuffer = GL15.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

        try
        {
            if (updateGeometry)
            {
                this.skinning.deform(this.tmpVertices, this.tmpNormals);
                this.processData(this.tmpVertices, this.tmpNormals);
                this.geometryOnGPU = false;
                this.tangentsValid = false;

                /* Orphan storage for new poses to avoid waiting on earlier actors' draws. */
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.vertexBuffer);
                GL15.glBufferData(GL15.GL_ARRAY_BUFFER, this.tmpVertices, GL15.GL_DYNAMIC_DRAW);
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.normalBuffer);
                GL15.glBufferData(GL15.GL_ARRAY_BUFFER, this.tmpNormals, GL15.GL_DYNAMIC_DRAW);
                this.geometryDirty = false;
            }

            if (needsTangents && !this.tangentsValid)
            {
                if (this.tmpTangents == null)
                {
                    this.tmpTangents = new float[this.count * 4];
                }

                BBSRendering.calculateTangents(this.tmpTangents, this.tmpVertices, this.tmpNormals, this.data.texData);
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.tangentBuffer);
                GL15.glBufferData(GL15.GL_ARRAY_BUFFER, this.tmpTangents, GL15.GL_DYNAMIC_DRAW);
                this.tangentsValid = true;
            }
        }
        finally
        {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousBuffer);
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
            this.colorValid = false;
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

    /** Uploads the color of every vertex: the tint of the draw, with the alpha of the draw times the alpha of the vertex. */
    private void uploadColors(float r, float g, float b, float a)
    {
        if (this.colorValid && this.lastColor[0] == r && this.lastColor[1] == g && this.lastColor[2] == b && this.lastColor[3] == a)
        {
            return;
        }

        if (this.colorBytes == null)
        {
            this.colorBytes = BufferUtils.createByteBuffer(this.count * 4);
        }

        byte red = toByte(r);
        byte green = toByte(g);
        byte blue = toByte(b);

        this.colorBytes.clear();

        for (int vertex = 0; vertex < this.count; vertex++)
        {
            this.colorBytes.put(red).put(green).put(blue).put(toByte(a * this.vertexAlphas[vertex]));
        }

        this.colorBytes.flip();

        int previousBuffer = GL15.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

        try
        {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.colorBuffer);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, this.colorBytes, GL15.GL_DYNAMIC_DRAW);
        }
        finally
        {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousBuffer);
        }

        this.lastColor[0] = r;
        this.lastColor[1] = g;
        this.lastColor[2] = b;
        this.lastColor[3] = a;
        this.colorValid = true;
    }

    private static byte toByte(float value)
    {
        return (byte) Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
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

    public void render(GlProgram shader, PoseStack stack, float r, float g, float b, float a, StencilMap stencilMap, int light, int overlay)
    {
        this.render(shader, stack, r, g, b, a, stencilMap, light, overlay, Map.of());
    }

    public void render(GlProgram shader, PoseStack stack, float r, float g, float b, float a, StencilMap stencilMap, int light, int overlay, Map<String, Link> textures)
    {
        this.render(shader, stack, r, g, b, a, stencilMap, light, overlay, textures, MaterialDrawSettings.defaults());
    }

    public void render(GlProgram shader, PoseStack stack, float r, float g, float b, float a, StencilMap stencilMap, int light, int overlay, Map<String, Link> textures, MaterialDrawSettings materials)
    {
        if (!GlState.isOpenGl())
        {
            this.renderRenderPearl(shader, stack, r, g, b, a, stencilMap, light, overlay, textures, materials);

            return;
        }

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
            this.uploadColors(r, g, b, a);
        }
        else
        {
            GL30.glVertexAttrib4f(Attributes.COLOR, r, g, b, a);
        }

        GL30.glVertexAttribI2i(Attributes.OVERLAY_UV, overlay & '\uffff', overlay >> 16 & '\uffff');
        GL30.glVertexAttribI2i(Attributes.LIGHTMAP_UV, stencilMap == null ? light & '\uffff' : 0, stencilMap == null ? light >> 16 & '\uffff' : 0);

        int original = ModelVAORenderer.getTexture();
        try (ShaderDrawScope scope = new ShaderDrawScope(shader,
            new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose())))
        {
            ModelVAORenderer.setupUniforms(stack, shader);

            GlState._glUseProgram(shader.getProgramId());

            GlState._activeTexture(GL30.GL_TEXTURE0);
            GlState._bindTexture(GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D));

            GL30.glBindVertexArray(this.vao);

            GL30.glEnableVertexAttribArray(Attributes.POSITION);
            GL30.glEnableVertexAttribArray(Attributes.TEXTURE_UV);
            GL30.glEnableVertexAttribArray(Attributes.NORMAL);

            int previousArrayBuffer = GL15.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

            if (positionTexture)
            {
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, GlintModelPass.isFormUv() ? this.formUvBuffer() : this.texCoordBuffer);
                GL30.glVertexAttribPointer(Attributes.COLOR, 2, GL30.GL_FLOAT, false, 0, 0);
                GL30.glEnableVertexAttribArray(Attributes.COLOR);
            }

            if (bonePicking) GL30.glEnableVertexAttribArray(Attributes.LIGHTMAP_UV);
            if (hasShaders) GL30.glEnableVertexAttribArray(IrisVertexAttributes.TANGENTS);
            if (hasShaders) GL30.glEnableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);

            if (perVertexColor) GL30.glEnableVertexAttribArray(Attributes.COLOR);

            this.drawTextures(shader, stack, scope, textures, materials, original);

            if (perVertexColor || positionTexture) GL30.glDisableVertexAttribArray(Attributes.COLOR);

            if (positionTexture)
            {
                /* Put the slot of the color back to its own buffer */
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.colorBuffer);
                GL30.glVertexAttribPointer(Attributes.COLOR, 4, GL30.GL_UNSIGNED_BYTE, true, 0, 0);
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
            }

            GL30.glDisableVertexAttribArray(Attributes.POSITION);
            GL30.glDisableVertexAttribArray(Attributes.TEXTURE_UV);
            GL30.glDisableVertexAttribArray(Attributes.NORMAL);

            if (bonePicking) GL30.glDisableVertexAttribArray(Attributes.LIGHTMAP_UV);
            if (hasShaders) GL30.glDisableVertexAttribArray(IrisVertexAttributes.TANGENTS);
            if (hasShaders) GL30.glDisableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);
        }
    }

    private void renderRenderPearl(GlProgram shader, PoseStack stack, float r, float g, float b, float a, StencilMap stencilMap, int light, int overlay, Map<String, Link> textures, MaterialDrawSettings materials)
    {
        this.updateVertexAlpha();

        float[] perVertexAlpha = this.vertexAlphaActive && !this.solidAlpha ? this.vertexAlphas : null;
        int effectiveLight = stencilMap == null ? light : 0;
        /* Like the light buffer of OpenGL, picking gives every vertex the index of its bone as UV2 */
        int[] perVertexLight = stencilMap != null && stencilMap.increment ? this.getPickingLight() : null;
        Matrix4f modelView = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose());
        RenderPipeline basePipeline = ModelVAORenderer.resolveEntityPipeline(shader);

        BBSShaders.recordPipeline(basePipeline);

        int original = ModelVAORenderer.getTexture();

        try (ShaderDrawScope scope = new ShaderDrawScope(shader, modelView))
        {
            ModelVAORenderer.setupUniforms(stack, shader);

            MaterialTable table = materials == null ? null : materials.table();
            boolean perBoneCulling = table != null && table.hasCulling();

            if (textures.isEmpty() && this.boneFilter == null && !perBoneCulling)
            {
                RenderPearlModelMesh.drawTriangles(this.meshArrays(perVertexAlpha, perVertexLight), this.retainedMesh(), this.retainedVersion,
                    DefaultVertexFormat.ENTITY, basePipeline, modelView, r, g, b, a, effectiveLight, overlay, 0, this.count);

                return;
            }

            if (this.textureRanges == null)
            {
                this.textureRanges = BoneTextureRanges.compile(this.data.boneIndexData, this.data.weightData);
            }

            try
            {
                Link active = null;
                MaterialCulling activeCulling = MaterialCulling.MODEL;
                int first = 0;
                int drawCount = 0;

                for (BoneTextureRanges.Range range : this.textureRanges)
                {
                    if (!this.drawsBone(range.bone()))
                    {
                        if (drawCount > 0)
                        {
                            this.drawRenderPearlRange(basePipeline, modelView, active, activeCulling, original, first, drawCount, r, g, b, a, perVertexAlpha, perVertexLight, effectiveLight, overlay);
                        }

                        drawCount = 0;
                        continue;
                    }

                    String boneName = range.bone() >= 0 && range.bone() < this.armature.orderedBones.size()
                        ? this.armature.orderedBones.get(range.bone()).name : "";
                    Link texture = boneName.isEmpty() ? null : textures.get(boneName);
                    MaterialCulling boneCulling = perBoneCulling ? table.resolveCulling("", boneName) : MaterialCulling.MODEL;

                    if (drawCount > 0 && (!Objects.equals(active, texture) || activeCulling != boneCulling))
                    {
                        this.drawRenderPearlRange(basePipeline, modelView, active, activeCulling, original, first, drawCount, r, g, b, a, perVertexAlpha, perVertexLight, effectiveLight, overlay);
                        drawCount = 0;
                    }

                    if (drawCount == 0)
                    {
                        first = range.first();
                    }

                    active = texture;
                    activeCulling = boneCulling;
                    drawCount += range.count();
                }

                if (drawCount > 0)
                {
                    this.drawRenderPearlRange(basePipeline, modelView, active, activeCulling, original, first, drawCount, r, g, b, a, perVertexAlpha, perVertexLight, effectiveLight, overlay);
                }
            }
            finally
            {
                ModelVAORenderer.bindTexture(original);
            }
        }
    }

    private void drawRenderPearlRange(RenderPipeline basePipeline, Matrix4f modelView, Link texture, MaterialCulling culling,
        int original, int first, int count, float r, float g, float b, float a, float[] perVertexAlpha, int[] perVertexLight, int light, int overlay)
    {
        if (texture == null)
        {
            ShaderDrawScope.setShaderTexture(0, original);
        }
        else
        {
            BBSModClient.getTextures().bindTexture(texture);
        }

        boolean cull = culling == MaterialCulling.MODEL ? basePipeline.isCull() : culling.resolve(basePipeline.isCull());
        RenderPipeline pipeline = !cull ? PipelineVariants.doubleSided(basePipeline) : basePipeline;

        RenderPearlModelMesh.drawTriangles(this.meshArrays(perVertexAlpha, perVertexLight), this.retainedMesh(), this.retainedVersion,
            DefaultVertexFormat.ENTITY, pipeline, modelView, r, g, b, a, light, overlay, first, count);
    }

    private RenderPearlModelMesh.MeshArrays meshArrays(float[] perVertexAlpha, int[] perVertexLight)
    {
        return new RenderPearlModelMesh.MeshArrays(this.tmpVertices, this.tmpNormals, this.data.texData, null, perVertexAlpha, perVertexLight);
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

    private void drawTextures(GlProgram shader, PoseStack stack, ShaderDrawScope scope, Map<String, Link> textures, MaterialDrawSettings materials, int original)
    {
        MaterialTable table = materials == null ? null : materials.table();
        boolean perBonePbr = table != null && table.hasPerLimbOrMaterialEntries() && BBSRendering.isIrisShadersEnabled();
        boolean perBoneCulling = table != null && table.hasCulling();

        /* The program of the glint has no color slot, so the alpha of the bones cannot reach it per vertex: each run of a bone is drawn with the strength faded by the alpha of the bone */
        boolean fading = GlintModelPass.isDrawingLayer() && this.vertexAlphaActive && !this.solidAlpha && this.boneAlphas != null;

        if (textures.isEmpty() && this.boneFilter == null && !perBonePbr && !perBoneCulling && !fading)
        {
            int[] glintBlend = GlintModelPass.beforeDraw();
            GL30.glDrawArrays(GL30.GL_TRIANGLES, 0, this.count);
            GlintModelPass.afterDraw(glintBlend);
            return;
        }

        if (this.textureRanges == null)
        {
            this.textureRanges = BoneTextureRanges.compile(this.data.boneIndexData, this.data.weightData);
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
            for (BoneTextureRanges.Range range : this.textureRanges)
            {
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

                if (count > 0 && (!Objects.equals(active, texture) || !Objects.equals(activePbr, bonePbr) || activeCulling != boneCulling || activeAlpha != boneAlpha))
                {
                    this.drawRange(shader, stack, scope, active, activePbr, activeCulling, activeBone, materials, original, first, count, activeAlpha);
                    count = 0;
                }
                if (count == 0) first = range.first();
                active = texture;
                activePbr = bonePbr;
                activeCulling = boneCulling;
                activeBone = boneName;
                activeAlpha = boneAlpha;
                count += range.count();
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

    private void drawRange(GlProgram shader, PoseStack stack, ShaderDrawScope scope, Link texture, PbrValues bonePbr, MaterialCulling culling, String boneName, MaterialDrawSettings materials, int original, int first, int count, float alpha)
    {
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
        else BBSModClient.getTextures().bindTexture(texture);
        ModelVAORenderer.setupUniforms(stack, shader);

        boolean previousCulling = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        /* The face culling of the Material modifier holds only for the draw of this run of bones */
        if (culling != MaterialCulling.MODEL)
        {
            if (culling.resolve(previousCulling)) GlState._enableCull();
            else GlState._disableCull();
        }

        GlintModelPass.fadedByLimb(alpha, () ->
        {
            if (GlintModelPass.isDrawingLayer())
            {
                scope.updateModelView(new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose()));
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
            if (previousCulling) GlState._enableCull();
            else GlState._disableCull();
        }

        FramebufferEmission.afterDraw();
    }
}
