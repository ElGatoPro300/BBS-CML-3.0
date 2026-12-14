package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * GPU-side static {@link VertexBuffer} cache for {@link BakedStructure} layers.
 * Eliminates per-frame CPU vertex transformation for opaque unfiltered draws
 * outside Iris / effect-shader paths; rebuilds only when baked geometry or light changes.
 */
public class StructureGpuBuffer
{
    private record GpuLayer(RenderLayer target, VertexBuffer vbo)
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

        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.peek().getPositionMatrix());
        Matrix4f projection = RenderSystem.getProjectionMatrix();

        /* The buffer keeps the normals of the structure, so the lights go into its space, as the normal matrix does with the normals of the CPU path */
        Vector3f[] lights = RenderSystem.shaderLightDirections;
        Vector3f light0 = new Vector3f(lights[0]);
        Vector3f light1 = new Vector3f(lights[1]);
        Matrix3f toStructure = new Matrix3f(stack.peek().getNormalMatrix()).transpose();

        RenderSystem.setShaderLights(toStructure.transform(new Vector3f(light0)), toStructure.transform(new Vector3f(light1)));

        try
        {
            for (GpuLayer gpuLayer : this.layers)
            {
                gpuLayer.target().startDrawing();

                ShaderProgram shader = RenderSystem.getShader();

                if (shader == null)
                {
                    gpuLayer.target().endDrawing();

                    continue;
                }

                GlUniform chunkOffset = shader.getUniform("ChunkOffset");

                if (chunkOffset != null)
                {
                    chunkOffset.set(0F, 0F, 0F);
                }

                RenderSystem.setShaderColor(shade.r, shade.g, shade.b, shade.a);
                gpuLayer.vbo().bind();
                gpuLayer.vbo().draw(modelView, projection, shader);
                VertexBuffer.unbind();
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
                gpuLayer.target().endDrawing();
            }

            return true;
        }
        catch (Exception ex)
        {
            this.delete();

            return false;
        }
        finally
        {
            RenderSystem.setShaderLights(light0, light1);
        }
    }

    public void delete()
    {
        for (GpuLayer gpuLayer : this.layers)
        {
            if (!gpuLayer.vbo().isClosed())
            {
                gpuLayer.vbo().close();
            }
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
            RenderLayer target = BakedStructure.isTranslucentLayer(layer.layer())
                ? TexturedRenderLayers.getEntityTranslucentCull()
                : TexturedRenderLayers.getEntityCutout();

            BuiltBuffer built = buildLayerBuffer(target, layer, contextBlock, contextSky, skyOccluded);

            if (built == null)
            {
                continue;
            }

            VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);

            vbo.bind();
            vbo.upload(built);
            VertexBuffer.unbind();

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
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(target.getDrawMode(), target.getVertexFormat());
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
                .normal(nx, ny, nz).next();
        }

        return builder.endNullable();
    }
}
