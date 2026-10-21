package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.bobj.BOBJSkinning;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.iris.IrisVertexAttributes;
import mchorse.bbs_mod.utils.pose.BoneTextureRanges;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;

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

    private float[] tmpVertices;
    private float[] tmpNormals;
    private final BOBJSkinning skinning;
    private boolean tangentsValid;
    private float[] tmpTangents;
    private BOBJGpuSkinning gpuSkinning;
    private boolean gpuAttempted;
    private boolean geometryOnGPU;
    private boolean geometryDirty = true;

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

        GL30.glBindVertexArray(previousVAO);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousBuffer);
    }

    /**
     * Clean up resources which were used by this
     */
    public void delete()
    {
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
        boolean hasShaders = BBSRendering.isIrisShadersEnabled();
        boolean bonePicking = stencilMap != null && stencilMap.increment;

        GL30.glVertexAttrib4f(Attributes.COLOR, r, g, b, a);
        GL30.glVertexAttribI2i(Attributes.OVERLAY_UV, overlay & '\uffff', overlay >> 16 & '\uffff');
        GL30.glVertexAttribI2i(Attributes.LIGHTMAP_UV, stencilMap == null ? light & '\uffff' : 0, stencilMap == null ? light >> 16 & '\uffff' : 0);

        int original = ModelVAORenderer.getTexture();
        try (ShaderDrawScope scope = new ShaderDrawScope(shader,
            new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.peek().getPositionMatrix())))
        {
            ModelVAORenderer.setupUniforms(stack, shader);

            GlStateManager._glUseProgram(shader.getGlRef());

            GlStateManager._activeTexture(GL30.GL_TEXTURE0);
            GlStateManager._bindTexture(GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D));

            GL30.glBindVertexArray(this.vao);

            GL30.glEnableVertexAttribArray(Attributes.POSITION);
            GL30.glEnableVertexAttribArray(Attributes.TEXTURE_UV);
            GL30.glEnableVertexAttribArray(Attributes.NORMAL);

            if (bonePicking) GL30.glEnableVertexAttribArray(Attributes.LIGHTMAP_UV);
            if (hasShaders) GL30.glEnableVertexAttribArray(IrisVertexAttributes.TANGENTS);
            if (hasShaders) GL30.glEnableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);

            this.drawTextures(shader, stack, textures, original);

            GL30.glDisableVertexAttribArray(Attributes.POSITION);
            GL30.glDisableVertexAttribArray(Attributes.TEXTURE_UV);
            GL30.glDisableVertexAttribArray(Attributes.NORMAL);

            if (bonePicking) GL30.glDisableVertexAttribArray(Attributes.LIGHTMAP_UV);
            if (hasShaders) GL30.glDisableVertexAttribArray(IrisVertexAttributes.TANGENTS);
            if (hasShaders) GL30.glDisableVertexAttribArray(IrisVertexAttributes.MID_TEXTURE_UV);
        }
    }

    private void drawTextures(ShaderProgram shader, MatrixStack stack, Map<String, Link> textures, int original)
    {
        if (textures.isEmpty())
        {
            GL30.glDrawArrays(GL30.GL_TRIANGLES, 0, this.count);
            return;
        }

        if (this.textureRanges == null)
        {
            this.textureRanges = BoneTextureRanges.compile(this.data.boneIndexData, this.data.weightData);
        }
        try
        {
            Link active = null;
            int first = 0;
            int count = 0;
            for (BoneTextureRanges.Range range : this.textureRanges)
            {
                Link texture = range.bone() >= 0 && range.bone() < this.armature.orderedBones.size()
                    ? textures.get(this.armature.orderedBones.get(range.bone()).name) : null;
                if (count > 0 && !Objects.equals(active, texture))
                {
                    this.drawRange(shader, stack, active, original, first, count);
                    first = range.first();
                    count = 0;
                }
                active = texture;
                count += range.count();
            }
            if (count > 0) this.drawRange(shader, stack, active, original, first, count);
        }
        finally
        {
            ModelVAORenderer.bindTexture(original);
        }
    }

    private void drawRange(ShaderProgram shader, MatrixStack stack, Link texture, int original, int first, int count)
    {
        if (texture == null) ModelVAORenderer.bindTexture(original);
        else BBSModClient.getTextures().bindTexture(texture);
        ModelVAORenderer.setupUniforms(stack, shader);
        GL30.glDrawArrays(GL30.GL_TRIANGLES, first, count);
    }
}
