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
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.model.SoftFaceReplay;
import mchorse.bbs_mod.forms.renderers.outline.OutlineCubeMarking;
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

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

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
    /* The vertices the pass that is running draws */
    private int passFirst;
    private int passEnd;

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
        int previousVAO = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int previousBuffer = GL15.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        this.vao = GL30.glGenVertexArrays();

        GL30.glBindVertexArray(this.vao);

        this.vertexBuffer = GL30.glGenBuffers();
        this.normalBuffer = GL30.glGenBuffers();
        this.lightBuffer = GL30.glGenBuffers();
        this.texCoordBuffer = GL30.glGenBuffers();
        this.tangentBuffer = GL30.glGenBuffers();

        this.count = this.data.normData.length / 3;
        this.tmpVertices = new float[this.data.posData.length];
        this.tmpNormals = new float[this.data.normData.length];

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
            this.colorValid = false;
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
        boolean positionTexture = shader.getFormat() == VertexFormats.POSITION_TEXTURE;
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

        int currentVAO = GL30.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int currentElementArrayBuffer = GL30.glGetInteger(GL30.GL_ELEMENT_ARRAY_BUFFER_BINDING);

        ModelVAORenderer.setupUniforms(stack, shader);

        shader.bind();

        GL30.glBindVertexArray(this.vao);

        int previousArrayBuffer = GL15.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

        if (positionTexture)
        {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, GlintModelPass.isFormUv() ? this.formUvBuffer() : this.texCoordBuffer);
            GL30.glVertexAttribPointer(Attributes.COLOR, 2, GL30.GL_FLOAT, false, 0, 0);
            GL30.glEnableVertexAttribArray(Attributes.COLOR);
        }

        GL30.glEnableVertexAttribArray(Attributes.POSITION);
        GL30.glEnableVertexAttribArray(Attributes.TEXTURE_UV);
        GL30.glEnableVertexAttribArray(Attributes.NORMAL);

        if (perVertexColor) GL30.glEnableVertexAttribArray(Attributes.COLOR);

        if (bonePicking) GL30.glEnableVertexAttribArray(Attributes.LIGHTMAP_UV);
        if (hasShaders) GL30.glEnableVertexAttribArray(IrisVertexAttributes.TANGENTS);
        if (hasShaders) GL30.glEnableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);

        this.drawLayers(shader, stack, textures, materials);

        GL30.glDisableVertexAttribArray(Attributes.POSITION);
        GL30.glDisableVertexAttribArray(Attributes.TEXTURE_UV);
        GL30.glDisableVertexAttribArray(Attributes.NORMAL);

        if (perVertexColor || positionTexture) GL30.glDisableVertexAttribArray(Attributes.COLOR);

        if (positionTexture)
        {
            /* Put the slot of the color back to its own buffer */
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.colorBuffer);
            GL30.glVertexAttribPointer(Attributes.COLOR, 4, GL30.GL_UNSIGNED_BYTE, true, 0, 0);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
        }

        if (bonePicking) GL30.glDisableVertexAttribArray(Attributes.LIGHTMAP_UV);
        if (hasShaders) GL30.glDisableVertexAttribArray(IrisVertexAttributes.TANGENTS);
        if (hasShaders) GL30.glDisableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);

        shader.unbind();
        FramebufferEmission.afterDraw();

        GL30.glBindVertexArray(currentVAO);
        GL30.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, currentElementArrayBuffer);
    }

    /**
     * The outer layer of a player skin can be translucent and it writes depth: with no face culling its far faces go before its near ones,
     * or the triangles that happen to come later in the mesh are missing behind the near ones.
     */
    private void drawLayers(ShaderProgram shader, MatrixStack stack, Map<String, Link> textures, MaterialDrawSettings materials)
    {
        int outer = this.data.outerLayer;
        MaterialTable table = materials == null ? null : materials.table();

        /* A culling chosen per material takes the place of the one of these passes */
        if (outer < 0 || GL11.glIsEnabled(GL11.GL_CULL_FACE) || table != null && table.hasCulling())
        {
            this.drawPass(shader, stack, textures, materials, 0, this.count);

            return;
        }

        boolean flip = SoftFaceReplay.flipsWinding(RenderSystem.getModelViewMatrix(), stack.peek().getPositionMatrix());

        this.drawPass(shader, stack, textures, materials, 0, outer);
        SoftFaceReplay.single(true, flip, () -> this.drawPass(shader, stack, textures, materials, outer, this.count));
        SoftFaceReplay.single(false, flip, () -> this.drawPass(shader, stack, textures, materials, outer, this.count));
    }

    private void drawPass(ShaderProgram shader, MatrixStack stack, Map<String, Link> textures, MaterialDrawSettings materials, int first, int end)
    {
        this.passFirst = first;
        this.passEnd = end;
        this.drawTextures(shader, stack, textures, materials);
    }

    private void drawTextures(ShaderProgram shader, MatrixStack stack, Map<String, Link> textures, MaterialDrawSettings materials)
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

        if (this.textureRanges == null)
        {
            this.textureRanges = BoneTextureRanges.compile(this.data.boneIndexData, this.data.weightData);
        }
        int original = RenderSystem.getShaderTexture(0);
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
                int rangeFirst = Math.max(range.first(), this.passFirst);
                int rangeCount = Math.min(range.first() + range.count(), this.passEnd) - rangeFirst;

                if (rangeCount <= 0)
                {
                    continue;
                }

                /* A range of a bone the draw is not restricted to ends the run in progress */
                if (!this.drawsBone(range.bone()))
                {
                    if (count > 0) this.drawRange(shader, stack, active, activePbr, activeCulling, activeBone, materials, original, first, count, activeAlpha);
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
                    this.drawRange(shader, stack, active, activePbr, activeCulling, activeBone, materials, original, first, count, activeAlpha);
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
            if (count > 0) this.drawRange(shader, stack, active, activePbr, activeCulling, activeBone, materials, original, first, count, activeAlpha);
        }
        finally
        {
            RenderSystem.setShaderTexture(0, original);
        }
    }

    private boolean drawsBone(int bone)
    {
        return this.boneFilter == null || bone >= 0 && bone < this.boneFilter.length && this.boneFilter[bone];
    }

    private void drawRange(ShaderProgram shader, MatrixStack stack, Link texture, PbrValues bonePbr, MaterialCulling culling, String boneName, MaterialDrawSettings materials, int original, int first, int count, float alpha)
    {
        Link base = materials == null ? null : materials.baseTexture();
        Link resolved = texture != null ? texture : base;

        if (resolved != null && bonePbr != null && !bonePbr.isNeutral())
        {
            FormPbrBinder.bindResolved(resolved, bonePbr, materials.tableOwner(), "|" + boneName);
        }
        else if (texture == null)
        {
            RenderSystem.setShaderTexture(0, original);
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

        /* The strength of the glint is uploaded to the program by the setup and the bind, so the fade of the bone has to be in place before them */
        GlintModelPass.fadedByLimb(alpha, () ->
        {
            ModelVAORenderer.setupUniforms(stack, shader);
            shader.bind();
        });

        boolean previousCulling = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        /* The face culling of the Material modifier holds only for the draw of this run of bones */
        if (culling != MaterialCulling.MODEL)
        {
            if (culling.resolve(previousCulling)) RenderSystem.enableCull();
            else RenderSystem.disableCull();
        }

        int[] glintBlend = GlintModelPass.beforeDraw();
        GL30.glDrawArrays(GL30.GL_TRIANGLES, first, count);
        GlintModelPass.afterDraw(glintBlend);

        if (culling != MaterialCulling.MODEL)
        {
            if (previousCulling) RenderSystem.enableCull();
            else RenderSystem.disableCull();
        }

        FramebufferEmission.afterDraw();
    }
}
