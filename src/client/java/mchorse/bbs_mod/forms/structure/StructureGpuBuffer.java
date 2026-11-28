package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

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
    private record GpuLayer(RenderLayer target, ImmediateDraw.Mesh vbo)
    {}

    private final List<GpuLayer> layers = new ArrayList<>();

    private BakedStructure cachedBaked;
    private int cachedLight = Integer.MIN_VALUE;

    public boolean draw(BakedStructure baked, MatrixStack stack, int contextLight, Color shade)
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

        Matrix4f modelView = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.peek().getPositionMatrix());
        Matrix4f projection = BBSRendering.getProjectionMatrix();

        try
        {
            for (GpuLayer gpuLayer : this.layers)
            {
                ShaderProgram shader = BBSRendering.getImmediateProgram(gpuLayer.target().getRenderPipeline());
                if (shader == null || shader == ShaderProgram.INVALID)
                {
                    return false;
                }

                try (RenderPassState state = new RenderPassState())
                {
                    ShaderDrawScope.setShaderTexture(0, ShaderDrawScope.getLayerTextureId(gpuLayer.target()));
                    GlStateManager._enableDepthTest();
                    GlStateManager._depthFunc(GL11.GL_LEQUAL);
                    GlStateManager._depthMask(true);
                    GlStateManager._disableBlend();
                    if (gpuLayer.target().getRenderPipeline().isCull())
                    {
                        GlStateManager._enableCull();
                    }
                    else
                    {
                        GlStateManager._disableCull();
                    }
                    ShaderDrawScope.setColor(shade.r, shade.g, shade.b, shade.a);
                    ImmediateDraw.draw(gpuLayer.vbo(), gpuLayer.target().getRenderPipeline(), shader, modelView);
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

            RenderLayer target = BakedStructure.isTranslucentLayer(layer.layer())
                ? TexturedRenderLayers.getItemTranslucentCull()
                : TexturedRenderLayers.getEntityCutout();

            BuiltBuffer built = buildLayerBuffer(target, layer, contextBlock, contextSky, skyOccluded);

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

    private static BuiltBuffer buildLayerBuffer(
        RenderLayer target,
        BakedStructure.BakedLayer layer,
        int contextBlock,
        int contextSky,
        boolean skyOccluded
    )
    {
        BufferBuilder builder = Tessellator.getInstance().begin(target.getDrawMode(), target.getVertexFormat());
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

            builder.vertex(x, y, z)
                .color(r, g, b, a)
                .texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(lightU, lightV)
                .normal(nx, ny, nz);
        }

        return builder.endNullable();
    }
}
