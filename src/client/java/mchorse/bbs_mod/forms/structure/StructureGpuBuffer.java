package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * GPU-side static {@link ImmediateDraw.Mesh} cache for {@link BakedStructure} layers.
 * Eliminates per-frame CPU vertex transformation for opaque unfiltered draws
 * outside Iris / effect-shader paths; rebuilds only when baked geometry or light changes.
 */
public class StructureGpuBuffer
{
    private record GpuLayer(RenderType target, ImmediateDraw.Mesh vbo)
    {}

    private final List<GpuLayer> layers = new ArrayList<>();

    private BakedStructure cachedBaked;
    private int cachedLight = Integer.MIN_VALUE;

    public boolean draw(BakedStructure baked, PoseStack stack, int contextLight, Color shade)
    {
        if (baked == null || baked.layers().isEmpty())
        {
            return false;
        }

        SodiumSpriteHook.markActive(baked.sprites());

        if (!this.ensureUploaded(baked, contextLight))
        {
            return false;
        }

        Matrix4f modelView = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose());

        try
        {
            for (GpuLayer gpuLayer : this.layers)
            {
                GlProgram shader = BBSRendering.getImmediateProgram(RenderPipelineUtils.pipeline(gpuLayer.target()));
                if (GlState.isOpenGl() && (shader == null || shader.getProgramId() <= 0))
                {
                    return false;
                }

                try (RenderPassState state = new RenderPassState())
                {
                    GlState._enableDepthTest();
                    GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
                    GlState._depthMask(true);
                    GlState._disableBlend(0);
                    if (RenderPipelineUtils.pipeline(gpuLayer.target()).isCull())
                    {
                        GlState._enableCull();
                    }
                    else
                    {
                        GlState._disableCull();
                    }
                    ShaderDrawScope.setColor(shade.r, shade.g, shade.b, shade.a);
                    ImmediateDraw.draw(gpuLayer.vbo(), RenderPipelineUtils.pipeline(gpuLayer.target()), shader, modelView, gpuLayer.target());
                }
                finally
                {
                    ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
                }
            }

            return true;
        }
        catch (Exception ex)
        {
            this.delete();

            return false;
        }
    }

    public void delete()
    {
        for (GpuLayer gpuLayer : this.layers)
        {
            gpuLayer.vbo().close();
        }

        this.layers.clear();
        this.cachedBaked = null;
        this.cachedLight = Integer.MIN_VALUE;
    }

    private boolean ensureUploaded(BakedStructure baked, int contextLight)
    {
        if (this.cachedBaked == baked && this.cachedLight == contextLight && !this.layers.isEmpty())
        {
            return true;
        }

        this.delete();

        int contextBlock = contextLight & 0xFFFF;
        int contextSky = (contextLight >> 16) & 0xFFFF;
        boolean skyOccluded = baked.hasSkyOcclusion();

        for (BakedStructure.BakedLayer layer : baked.layers())
        {
            if (layer.vertexCount() <= 0)
            {
                continue;
            }

            /* The baked colors carry no face shading (see StructureLighting), so the entity layers shade the faces by their normal */
            RenderType target = BakedStructure.isTranslucentLayer(layer.layer())
                ? Sheets.translucentItemSheet()
                : Sheets.cutoutBlockItemSheet();

            MeshData built = buildLayerBuffer(target, layer, contextBlock, contextSky, skyOccluded);

            if (built == null)
            {
                continue;
            }

            ImmediateDraw.Mesh vbo = ImmediateDraw.upload(built);

            this.layers.add(new GpuLayer(target, vbo));
        }

        this.cachedBaked = baked;
        this.cachedLight = contextLight;

        return !this.layers.isEmpty();
    }

    private static MeshData buildLayerBuffer(
        RenderType target,
        BakedStructure.BakedLayer layer,
        int contextBlock,
        int contextSky,
        boolean skyOccluded
    )
    {
        BufferBuilder builder = Tesselator.getInstance().begin(target.primitiveTopology(), target.format());
        ByteBuffer buf = layer.data();
        int count = layer.vertexCount();

        for (int i = 0; i < count; i++)
        {
            int base = i * BakedBuffer.STRIDE;
            float x = buf.getFloat(base);
            float y = buf.getFloat(base + 4);
            float z = buf.getFloat(base + 8);
            int r = buf.get(base + 12) & 0xFF;
            int g = buf.get(base + 13) & 0xFF;
            int b = buf.get(base + 14) & 0xFF;
            int a = buf.get(base + 15) & 0xFF;
            float u = buf.getFloat(base + 16);
            float v = buf.getFloat(base + 20);
            int bakedLight = buf.getInt(base + 24);
            int bakedBlock = bakedLight & 0xFFFF;
            int bakedSky = (bakedLight >>> 16) & 0xFFFF;
            float nx = buf.get(base + 28) / 127F;
            float ny = buf.get(base + 29) / 127F;
            float nz = buf.get(base + 30) / 127F;
            int lightU = Math.max(bakedBlock, contextBlock);
            int lightV = skyOccluded ? Math.min(bakedSky, contextSky) : contextSky;

            builder.addVertex(x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setUv2(lightU, lightV)
                .setNormal(nx, ny, nz);
        }

        return builder.build();
    }
}
