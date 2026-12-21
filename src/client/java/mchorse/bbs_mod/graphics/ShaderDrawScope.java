package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.iris.IrisLayerUnwrapper;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

/** Binds the engine's uniform blocks for retained BBS meshes without changing the render target. */
public final class ShaderDrawScope implements AutoCloseable
{
    private static final ThreadLocal<Vector4f> COLOR = ThreadLocal.withInitial(() -> new Vector4f(1F));
    private static final ThreadLocal<Matrix4f> TEXTURE_MATRIX = ThreadLocal.withInitial(Matrix4f::new);
    private static final ThreadLocal<TextureHandle[]> BOUND_TEXTURES = ThreadLocal.withInitial(() -> new TextureHandle[8]);
    private static final ThreadLocal<TextureHandle> MASK_TEXTURE = new ThreadLocal<>();
    private static final ThreadLocal<TextureHandle> BODY_MASK_TEXTURE = new ThreadLocal<>();
    private static final ThreadLocal<TextureHandle> GLINT_MASK_TEXTURE = new ThreadLocal<>();
    private static final ThreadLocal<Matrix4f> CURRENT_MODEL_VIEW = new ThreadLocal<>();
    private static final ThreadLocal<RenderPipeline> CURRENT_PIPELINE = new ThreadLocal<>();

    private final RenderPassState state = new RenderPassState();
    private final Matrix4f previousModelView;
    private final RenderPipeline previousPipeline;

    private record Binding(int slot, int buffer, long offset, long length)
    {}

    /** The modulation of the current scoped draw, shared by retained meshes and vanilla layers. */
    public static Vector4fc getColor()
    {
        return COLOR.get();
    }

    public static float[] getColorArray()
    {
        Vector4f color = COLOR.get();

        return new float[] {color.x, color.y, color.z, color.w};
    }

    public static void setColor(float red, float green, float blue, float alpha)
    {
        if (red == 1F && green == 1F && blue == 1F && alpha == 1F)
        {
            COLOR.remove();
        }
        else
        {
            COLOR.set(new Vector4f(red, green, blue, alpha));
        }
    }

    public static Matrix4f getTextureMatrix()
    {
        return new Matrix4f(TEXTURE_MATRIX.get());
    }

    public static void setTextureMatrix(Matrix4f matrix)
    {
        if (matrix == null)
        {
            TEXTURE_MATRIX.remove();
        }
        else
        {
            TEXTURE_MATRIX.set(new Matrix4f(matrix));
        }
    }

    public static void resetTextureMatrix()
    {
        TEXTURE_MATRIX.remove();
    }

    public static void setBoundTexture(int unit, TextureHandle texture)
    {
        if (unit >= 0 && unit < 8)
        {
            BOUND_TEXTURES.get()[unit] = texture;
        }
    }

    public static TextureHandle getBoundTexture(int unit)
    {
        if (unit >= 0 && unit < 8)
        {
            return BOUND_TEXTURES.get()[unit];
        }

        return null;
    }

    public static TextureHandle getMaskTexture()
    {
        return MASK_TEXTURE.get();
    }

    public static void setMaskTexture(TextureHandle texture)
    {
        if (texture == null)
        {
            MASK_TEXTURE.remove();
        }
        else
        {
            MASK_TEXTURE.set(texture);
        }
    }

    public static TextureHandle getBodyMaskTexture()
    {
        return BODY_MASK_TEXTURE.get();
    }

    public static void setBodyMaskTexture(TextureHandle texture)
    {
        if (texture == null)
        {
            BODY_MASK_TEXTURE.remove();
        }
        else
        {
            BODY_MASK_TEXTURE.set(texture);
        }
    }

    public static TextureHandle getGlintMaskTexture()
    {
        return GLINT_MASK_TEXTURE.get();
    }

    public static void setGlintMaskTexture(TextureHandle texture)
    {
        if (texture == null)
        {
            GLINT_MASK_TEXTURE.remove();
        }
        else
        {
            GLINT_MASK_TEXTURE.set(texture);
        }
    }

    public static Matrix4f getCurrentModelView()
    {
        return CURRENT_MODEL_VIEW.get();
    }

    public static RenderPipeline getCurrentPipeline()
    {
        return CURRENT_PIPELINE.get();
    }

    public static void setCurrentPipeline(RenderPipeline pipeline)
    {
        if (pipeline == null)
        {
            CURRENT_PIPELINE.remove();
        }
        else
        {
            CURRENT_PIPELINE.set(pipeline);
        }
    }

    public static int getShaderTexture(int unit)
    {
        return GpuTextureRegistry.idFor(getBoundTexture(unit));
    }

    public static void setShaderTexture(int unit, int textureId)
    {
        setBoundTexture(unit, GpuTextureRegistry.getHandle(textureId));
    }

    public static void setShaderTexture(int unit, Identifier id)
    {
        TextureHandle handle = id == null ? null : Minecraft.getInstance().getTextureManager().getTexture(id);

        if (handle != null)
        {
            GpuTextureRegistry.idFor(handle, id);
        }

        setBoundTexture(unit, handle);
    }

    public static int getTextureGlId(TextureHandle texture)
    {
        if (texture == null)
        {
            return 0;
        }

        return GpuTextureRegistry.idFor(texture);
    }

    public static int getTextureGlId(Identifier id)
    {
        if (id == null)
        {
            return 0;
        }

        TextureHandle handle = Minecraft.getInstance().getTextureManager().getTexture(id);

        return GpuTextureRegistry.idFor(handle, id);
    }

    public static int getLayerTextureId(RenderType layer)
    {
        PreparedRenderType.Texture texture = getLayerTexture(layer);

        if (texture == null || texture.textureView() == null)
        {
            return 0;
        }

        return GpuTextureRegistry.idForView(texture.textureView(), texture.sampler());
    }

    private static PreparedRenderType.Texture getLayerTexture(RenderType layer)
    {
        if (layer == null)
        {
            return null;
        }

        if (BBSRendering.isIrisLoaded())
        {
            layer = IrisLayerUnwrapper.unwrap(layer);
        }

        for (PreparedRenderType.Texture texture : LayerTextures.of(layer))
        {
            if ("Sampler0".equals(texture.name()))
            {
                return texture;
            }
        }

        return null;
    }

    public static Matrix4f readProjection()
    {
        GpuBufferSlice slice = RenderSystem.getProjectionMatrixBuffer();
        if (slice == null)
        {
            return new Matrix4f();
        }
        /* A readback waits for every queued GPU command, which costs whole frames with shader packs. */
        Matrix4f cached = ProjectionCache.get(slice);
        if (cached != null)
        {
            return cached;
        }
        return new Matrix4f();
    }

    public ShaderDrawScope(RenderPipeline shader, Matrix4f modelView)
    {
        this(shader, modelView, true);
    }

    public ShaderDrawScope(RenderPipeline shader, Matrix4f modelView, boolean lightingTextures)
    {
        this(shader, modelView, lightingTextures, new Matrix4f());
    }

    /** @param textureMatrix UV transform of the drawn layer (e.g. scrolling glint), identity otherwise */
    public ShaderDrawScope(RenderPipeline shader, Matrix4f modelView, boolean lightingTextures, Matrix4f textureMatrix)
    {
        this(shader, modelView, lightingTextures, textureMatrix, false);
    }

    /** @param preserveUnit0Sampler true only when the caller explicitly bound a RenderType GlSampler on unit 0 */
    public ShaderDrawScope(RenderPipeline shader, Matrix4f modelView, boolean lightingTextures, Matrix4f textureMatrix, boolean preserveUnit0Sampler)
    {
        this.previousModelView = CURRENT_MODEL_VIEW.get();
        this.previousPipeline = CURRENT_PIPELINE.get();

        if (modelView != null)
        {
            CURRENT_MODEL_VIEW.set(new Matrix4f(modelView));
        }

        RenderPipeline resolvedPipeline = BBSShaders.pipelineOf(shader);

        if (resolvedPipeline == null)
        {
            resolvedPipeline = CURRENT_PIPELINE.get();
        }

        if (resolvedPipeline != null)
        {
            resolvedPipeline = BBSRendering.resolveImmediatePipeline(resolvedPipeline);
        }

        if (resolvedPipeline != null)
        {
            CURRENT_PIPELINE.set(resolvedPipeline);
        }

        BBSUniforms.MODEL.set("ViewRotationMat", InverseView.get());
    }

    /** Moves the scope to another part transform without re-capturing state or re-running Iris program setup. */
    public void updateModelView(Matrix4f modelView)
    {
        if (modelView != null)
        {
            CURRENT_MODEL_VIEW.set(new Matrix4f(modelView));
        }
    }

    @Override
    public void close()
    {
        if (this.previousModelView == null)
        {
            CURRENT_MODEL_VIEW.remove();
        }
        else
        {
            CURRENT_MODEL_VIEW.set(this.previousModelView);
        }

        if (this.previousPipeline == null)
        {
            CURRENT_PIPELINE.remove();
        }
        else
        {
            CURRENT_PIPELINE.set(this.previousPipeline);
        }

        this.state.close();
    }
}
