package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.mixin.client.GlGpuBufferAccessor;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlSampler;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.opengl.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/** Binds the engine's uniform blocks for retained BBS meshes without changing the render target. */
public final class ShaderDrawScope implements AutoCloseable
{
    private final GlProgram shader;
    private final boolean irisProgram;
    private final RenderPassState state = new RenderPassState();
    private final List<Binding> bindings = new ArrayList<>();
    private final int uniformBuffer = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
    private final int[] samplers = new int[5];

    private record Binding(int slot, int buffer, long offset, long length)
    {}

    public static Matrix4f readProjection()
    {
        GpuBufferSlice slice = RenderSystem.getProjectionMatrixBuffer();
        if (slice == null)
        {
            return new Matrix4f();
        }
        int previous = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
        try (MemoryStack stack = MemoryStack.stackPush())
        {
            FloatBuffer data = stack.mallocFloat(16);
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, ((GlGpuBufferAccessor) slice.buffer()).bbs$getId());
            GL15.glGetBufferSubData(GL31.GL_UNIFORM_BUFFER, slice.offset(), data);
            return new Matrix4f(data);
        }
        finally
        {
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, previous);
        }
    }

    public ShaderDrawScope(GlProgram shader, Matrix4f modelView)
    {
        this(shader, modelView, true);
    }

    public ShaderDrawScope(GlProgram shader, Matrix4f modelView, boolean lightingTextures)
    {
        this.shader = shader;
        GlStateManager._glUseProgram(shader.getProgramId());
        this.bind(shader, "Projection", RenderSystem.getProjectionMatrixBuffer());
        this.bind(shader, "Fog", RenderSystem.getShaderFog());
        this.bind(shader, "Lighting", RenderSystem.getShaderLights());
        if (RenderSystem.getGlobalSettingsUniform() != null)
        {
            this.bind(shader, "Globals", RenderSystem.getGlobalSettingsUniform().slice());
        }
        this.bind(shader, "DynamicTransforms", RenderSystem.getDynamicUniforms().writeTransform(modelView, new Vector4f(1F), new Vector3f(), new Matrix4f()));

        for (int i = 0; i < this.samplers.length; i++)
        {
            this.samplers[i] = GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING, i);
            GL33.glBindSampler(i, 0);
            int location = GL20.glGetUniformLocation(shader.getProgramId(), "Sampler" + i);
            if (location >= 0)
            {
                GL20.glUniform1i(location, i);
            }
        }
        if (lightingTextures)
        {
            Minecraft client = Minecraft.getInstance();
            this.bindTexture(1, client.gameRenderer.overlayTexture().getTextureView());
            this.bindTexture(2, client.gameRenderer.lightmap());
        }
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int viewRotation = GL20.glGetUniformLocation(shader.getProgramId(), "ViewRotationMat");
        if (viewRotation >= 0)
        {
            GL20.glUniformMatrix3fv(viewRotation, false, InverseView.get().get(new float[9]));
        }
        this.irisProgram = BBSRendering.isIrisLoaded() && IrisUtils.setupProgram(shader, modelView);
    }

    private void bindTexture(int unit, GpuTextureView view)
    {
        if (view != null && view.texture() instanceof GlTexture texture)
        {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
            GlStateManager._bindTexture(texture.glId());
            GlSampler sampler = (GlSampler) RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            GL33.glBindSampler(unit, sampler.getId());
        }
    }

    public void updateModelView(Matrix4f modelView)
    {
        if (this.shader.getUniform("DynamicTransforms") instanceof Uniform.Ubo block)
        {
            GpuBufferSlice slice = RenderSystem.getDynamicUniforms().writeTransform(modelView, new Vector4f(1F), new Vector3f(), new Matrix4f());
            GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, block.blockBinding(),
                ((GlGpuBufferAccessor) slice.buffer()).bbs$getId(), slice.offset(), slice.length());
        }
    }

    private void bind(GlProgram shader, String name, GpuBufferSlice slice)
    {
        if (slice != null && shader.getUniform(name) instanceof Uniform.Ubo block)
        {
            int slot = block.blockBinding();
            this.bindings.add(new Binding(slot, GL30.glGetIntegeri(GL31.GL_UNIFORM_BUFFER_BINDING, slot),
                GL32.glGetInteger64i(GL31.GL_UNIFORM_BUFFER_START, slot), GL32.glGetInteger64i(GL31.GL_UNIFORM_BUFFER_SIZE, slot)));
            GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, slot, ((GlGpuBufferAccessor) slice.buffer()).bbs$getId(), slice.offset(), slice.length());
        }
    }

    @Override
    public void close()
    {
        if (this.irisProgram)
        {
            IrisUtils.clearProgram(this.shader);
        }
        for (Binding binding : this.bindings)
        {
            if (binding.buffer() == 0 || binding.length() == 0)
            {
                GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, binding.slot(), binding.buffer());
            }
            else
            {
                GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, binding.slot(), binding.buffer(), binding.offset(), binding.length());
            }
        }
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, this.uniformBuffer);
        for (int i = 0; i < this.samplers.length; i++)
        {
            GL33.glBindSampler(i, this.samplers[i]);
        }
        this.state.close();
    }
}
