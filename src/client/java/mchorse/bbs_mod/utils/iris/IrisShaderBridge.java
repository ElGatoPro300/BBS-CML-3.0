package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.HoleScope;
import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;
import mchorse.bbs_mod.graphics.RenderPearlDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import net.minecraft.client.renderer.texture.TextureHandle;

import net.irisshaders.iris.pipeline.transform.ShaderResourceLayout;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.util.TextureViewAndSampler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Gives the programs of a shader pack the uniform blocks and the samplers of BBS that the patches declare in them. */
public final class IrisShaderBridge
{
    private IrisShaderBridge()
    {}

    /** Supplies BBS uniform blocks and custom samplers declared in {@code layout} to {@code drawResources} if missing. */
    public static Map<String, Object> supplyBbsUniformBlocks(Map<String, Object> drawResources, ShaderResourceLayout layout)
    {
        List<String> missingBlocks = null;
        List<String> missingSamplers = null;

        for (ShaderResourceLayout.Descriptor descriptor : layout.descriptors())
        {
            String name = descriptor.name();

            if (descriptor.kind() == ShaderResourceLayout.Kind.UNIFORM_BUFFER)
            {
                if (name.startsWith("BBS") && BBSUniforms.getBlock(name) != null
                    && (drawResources == null || !(drawResources.get(name) instanceof GpuBufferSlice)))
                {
                    if (missingBlocks == null)
                    {
                        missingBlocks = new ArrayList<>(4);
                    }

                    missingBlocks.add(name);
                }
            }
            else if (descriptor.kind() == ShaderResourceLayout.Kind.SAMPLER
                && isBbsCustomSampler(name)
                && (drawResources == null || !(drawResources.get(name) instanceof TextureViewAndSampler)))
            {
                if (missingSamplers == null)
                {
                    missingSamplers = new ArrayList<>(3);
                }

                missingSamplers.add(name);
            }
        }

        if (missingBlocks == null && missingSamplers == null)
        {
            return drawResources;
        }

        Map<String, Object> result = drawResources == null ? new HashMap<>() : new HashMap<>(drawResources);

        if (missingBlocks != null)
        {
            BBSUniforms.collectSlices(missingBlocks, result);
        }

        if (missingSamplers != null)
        {
            GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

            for (String samplerName : missingSamplers)
            {
                GpuTextureView holes = HoleSourcePatch.SAMPLER.equals(samplerName) ? HoleScope.picture() : null;

                if (holes != null)
                {
                    result.put(samplerName, new TextureViewAndSampler(holes, nearest));

                    continue;
                }

                TextureHandle handle = resolveBbsSamplerHandle(samplerName);
                GpuSampler fallbackSampler = "bbsMaskTexture".equals(samplerName) ? linear : nearest;

                if (handle != null && handle.textureView() != null && !handle.textureView().isClosed())
                {
                    result.put(samplerName, new TextureViewAndSampler(
                        handle.textureView(),
                        handle.sampler() != null ? handle.sampler() : fallbackSampler
                    ));
                }
                else
                {
                    /* Runs from ExtendedShader.apply, inside a render pass: peek only, never upload here.
                     * GameRendererMixin creates the white pixel at the start of every frame. */
                    Texture fallback = RenderPearlDraw.peekWhitePixel();

                    if (fallback != null && fallback.textureView() != null && !fallback.textureView().isClosed())
                    {
                        result.put(samplerName, new TextureViewAndSampler(fallback.textureView(), nearest));
                    }
                }
            }
        }

        return result;
    }

    /** @return the limit of alpha a program of the pack uses now: what fades has a lower one, and the shadow has rules of its own */
    public static float getAlphaLimit(float limit)
    {
        return BBSRendering.isIrisShadowPass() ? limit : BBSModClient.getSoftTransparency().getFade().cut(limit);
    }

    private static boolean isBbsCustomSampler(String name)
    {
        return "bbsMaskTexture".equals(name) || "bbsBodyMask".equals(name) || "bbsMask".equals(name) || HoleSourcePatch.SAMPLER.equals(name);
    }

    private static TextureHandle resolveBbsSamplerHandle(String name)
    {
        return switch (name)
        {
            case "bbsMaskTexture" -> ShaderDrawScope.getMaskTexture();
            case "bbsBodyMask" -> ShaderDrawScope.getBodyMaskTexture();
            case "bbsMask" -> ShaderDrawScope.getGlintMaskTexture();
            default -> null;
        };
    }

    /** Resolves the live {@link GpuTextureView} for a BBS custom sampler, falling back to a 1x1 white pixel. */
    public static GpuTextureView resolveBbsSamplerView(String name)
    {
        GpuTextureView holes = HoleSourcePatch.SAMPLER.equals(name) ? HoleScope.picture() : null;

        if (holes != null)
        {
            return holes;
        }

        TextureHandle handle = resolveBbsSamplerHandle(name);

        if (handle != null && handle.textureView() != null && !handle.textureView().isClosed())
        {
            return handle.textureView();
        }

        Texture fallback = RenderPearlDraw.getWhitePixel();

        return fallback != null && fallback.textureView() != null && !fallback.textureView().isClosed()
            ? fallback.textureView()
            : null;
    }

    /** Resolves the native {@link GpuSampler} for a BBS custom sampler. */
    public static GpuSampler resolveBbsNativeSampler(String name)
    {
        TextureHandle handle = resolveBbsSamplerHandle(name);

        if (handle != null && handle.sampler() != null)
        {
            return handle.sampler();
        }

        FilterMode mode = "bbsMaskTexture".equals(name) ? FilterMode.LINEAR : FilterMode.NEAREST;

        return RenderSystem.getSamplerCache().getClampToEdge(mode);
    }
}
