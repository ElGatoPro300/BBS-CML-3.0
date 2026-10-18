package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * BakedStructure
 *
 * Pre-tesselated structure mesh holding vertex buffers partitioned by RenderLayer.
 * Replayed efficiently each frame with custom matrix transformations and color tinting.
 */
public class BakedStructure
{
    /* Structures replay through entity shaders, which still require face normals in 26.2. */
    private static final VertexFormat BAKED_FORMAT = VertexFormat.builder(0)
        .addAttribute("Position", GpuFormat.RGB32_FLOAT)
        .addAttribute("Color", GpuFormat.RGBA8_UNORM)
        .addAttribute("UV0", GpuFormat.RG32_FLOAT)
        .addAttribute("UV2", GpuFormat.RG16_SINT)
        .addAttribute("Normal", GpuFormat.RGBA8_SNORM)
        .build();

    public static final RenderType OVERLAY_LAYER = Sheets.cutoutBlockItemSheet();

    private static final Direction[] DIRECTIONS = Direction.values();
    private static int globalGeneration;

    private final List<BakedLayer> layers = new ArrayList<>();
    private final Set<TextureAtlasSprite> sprites = new HashSet<>();
    private final StructureRenderWorld world;
    private final int generation;

    private record BakedLayer(ChunkSectionLayer layer, ByteBuffer data, int vertexCount)
    {}

    private BakedStructure(StructureRenderWorld world)
    {
        this.world = world;
        this.generation = globalGeneration;
    }

    public static void invalidateAll()
    {
        globalGeneration += 1;
    }

    public boolean isValidFor(StructureRenderWorld world)
    {
        return this.world == world && this.generation == globalGeneration;
    }

    public static BakedStructure bake(StructureRenderData data, StructureRenderWorld world, boolean renderFluid)
    {
        BakedStructure result = new BakedStructure(world);

        ModelBlockRenderer modelRenderer = new ModelBlockRenderer(true, true, Minecraft.getInstance().getBlockColors());
        FluidRenderer fluidRenderer = new FluidRenderer(Minecraft.getInstance().getModelManager().getFluidStateModelSet());
        RandomSource random = RandomSource.create();
        PoseStack matrices = new PoseStack();

        for (Map.Entry<BlockPos, BlockState> e : data.getBlocks().entrySet())
        {
            result.collectSprites(world, e.getKey(), e.getValue(), random);
        }

        for (ChunkSectionLayer layer : ChunkSectionLayer.values())
        {
            BufferBuilder builder = beginBuffer(PrimitiveTopology.QUADS, BAKED_FORMAT);

            for (Map.Entry<BlockPos, BlockState> e : data.getBlocks().entrySet())
            {
                BlockPos pos = e.getKey();
                BlockState state = e.getValue();
                FluidState fluid = state.getFluidState();

                if (renderFluid && !fluid.isEmpty())
                {
                    FluidModel fluidModel = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid);

                    if (fluidModel != null && fluidModel.layer() == layer)
                    {
                        fluidRenderer.tesselate(world, pos, (l) -> builder, state, fluid);
                    }
                }

                if (state.getRenderShape() == RenderShape.MODEL)
                {
                    BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);

                    if (model != null)
                    {
                        matrices.pushPose();
                        matrices.translate(pos.getX(), pos.getY(), pos.getZ());
                        modelRenderer.tesselateBlock(
                            (x, y, z, quad, instance) ->
                            {
                                if (quad.materialInfo().layer() == layer)
                                {
                                    builder.putBakedQuad(matrices.last(), quad, instance);
                                }
                            },
                            0F, 0F, 0F,
                            world, pos, state, model, state.getSeed(pos)
                        );
                        matrices.popPose();
                    }
                }
            }

            BakedBuffer baked = endAndNormalize(builder);

            if (baked == null || baked.data() == null)
            {
                continue;
            }

            ByteBuffer copy = baked.data();
            int vertexCount = baked.vertexCount();

            if (!layer.translucent())
            {
                forceOpaque(copy, vertexCount);
            }

            result.layers.add(new BakedLayer(layer, copy, vertexCount));
        }

        return result;
    }

    private void collectSprites(StructureRenderWorld world, BlockPos pos, BlockState state, RandomSource random)
    {
        if (state.getRenderShape() == RenderShape.MODEL)
        {
            BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);

            if (model != null)
            {
                List<BlockStateModelPart> parts = new ArrayList<>();
                model.collectParts(random, parts);

                for (BlockStateModelPart part : parts)
                {
                    for (Direction direction : DIRECTIONS)
                    {
                        for (BakedQuad quad : part.getQuads(direction))
                        {
                            this.sprites.add(quad.materialInfo().sprite());
                        }
                    }

                    for (BakedQuad quad : part.getQuads(null))
                    {
                        this.sprites.add(quad.materialInfo().sprite());
                    }
                }
            }
        }

        FluidState fluid = state.getFluidState();

        if (!fluid.isEmpty())
        {
            FluidModel fluidModel = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid);

            if (fluidModel != null)
            {
                if (fluidModel.stillMaterial() != null)
                {
                    this.sprites.add(fluidModel.stillMaterial().sprite());
                }
                if (fluidModel.flowingMaterial() != null)
                {
                    this.sprites.add(fluidModel.flowingMaterial().sprite());
                }
            }
        }
    }

    private static void forceOpaque(ByteBuffer copy, int count)
    {
        for (int i = 0; i < count; i++)
        {
            copy.put(i * BakedBuffer.STRIDE + 15, (byte) 0xFF);
        }
    }

    public static boolean usesEntityLayers()
    {
        return BBSRendering.isIrisShadersEnabled();
    }

    private static RenderType getEntityLayer(ChunkSectionLayer blockLayer)
    {
        if (blockLayer.translucent())
        {
            return Sheets.translucentItemSheet();
        }

        return Sheets.cutoutBlockItemSheet();
    }

    public void render(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, int tint)
    {
        this.render(entry, consumers, contextLight, tint, false);
    }

    public void render(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, int tint, boolean picking)
    {
        SodiumSpriteHook.markActive(this.sprites);

        Matrix4f pose = entry.pose();
        Matrix3f normalMatrix = entry.normal();
        int contextBlock = contextLight & 0xFFFF;
        int contextSky = (contextLight >> 16) & 0xFFFF;
        boolean shaders = usesEntityLayers();

        for (BakedLayer baked : this.layers)
        {
            RenderType target;

            if (shaders || picking)
            {
                target = getEntityLayer(baked.layer());
            }
            else if (baked.layer().translucent())
            {
                target = Sheets.translucentItemSheet();
            }
            else
            {
                target = Sheets.cutoutBlockItemSheet();
            }

            replay(consumers.getBuffer(target), baked, pose, normalMatrix, contextBlock, contextSky, tint, picking);
        }
    }

    public void renderOverlay(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, float strength)
    {
        int alpha = (int) (MathUtils.clamp(strength, 0F, 1F) * 255F);

        if (alpha <= 0)
        {
            return;
        }

        SodiumSpriteHook.markActive(this.sprites);

        VertexConsumer out = consumers.getBuffer(OVERLAY_LAYER);
        Matrix4f pose = entry.pose();
        Matrix3f normalMatrix = entry.normal();
        int contextBlock = contextLight & 0xFFFF;
        int contextSky = (contextLight >> 16) & 0xFFFF;

        int tint = (alpha << 24) | 0xFFFFFF;

        for (BakedLayer baked : this.layers)
        {
            replay(out, baked, pose, normalMatrix, contextBlock, contextSky, tint, false);
        }
    }

    private static void replay(VertexConsumer out, BakedLayer baked, Matrix4f pose, Matrix3f normalMatrix, int contextBlock, int contextSky, int tint, boolean picking)
    {
        Vector4f position = new Vector4f();
        Vector3f normal = new Vector3f();
        ByteBuffer buf = baked.data();
        int count = baked.vertexCount();

        int tintA = tint >>> 24;
        int tintR = (tint >> 16) & 0xFF;
        int tintG = (tint >> 8) & 0xFF;
        int tintB = tint & 0xFF;

        for (int i = 0; i < count; i++)
        {
            int base = i * BakedBuffer.STRIDE;

            position.set(buf.getFloat(base), buf.getFloat(base + 4), buf.getFloat(base + 8), 1F);
            pose.transform(position);

            int r = (buf.get(base + 12) & 0xFF) * tintR / 255;
            int g = (buf.get(base + 13) & 0xFF) * tintG / 255;
            int b = (buf.get(base + 14) & 0xFF) * tintB / 255;
            int a = (buf.get(base + 15) & 0xFF) * tintA / 255;

            float u = buf.getFloat(base + 16);
            float v = buf.getFloat(base + 20);

            int bakedBlock = buf.getInt(base + 24) & 0xFFFF;

            normal.set(buf.get(base + 28) / 127F, buf.get(base + 29) / 127F, buf.get(base + 30) / 127F);
            normalMatrix.transform(normal);

            int lightU = picking ? 0 : Math.max(bakedBlock, contextBlock);
            int lightV = picking ? 0 : contextSky;

            emitVertex(out, position.x, position.y, position.z, r, g, b, a, u, v,
                OverlayTexture.NO_OVERLAY, lightU, lightV, normal.x, normal.y, normal.z);
        }
    }

    private static BufferBuilder beginBuffer(PrimitiveTopology mode, VertexFormat format)
    {
        return Tesselator.getInstance().begin(mode, format);
    }

    private static BakedBuffer endAndNormalize(BufferBuilder builder)
    {
        MeshData built = builder.build();

        if (built == null)
        {
            return null;
        }

        MeshData.DrawState parameters = built.drawState();
        int count = parameters.vertexCount();
        ByteBuffer copy = normalize(built.vertexBuffer(), parameters.format(), count);

        built.close();

        return new BakedBuffer(copy, count);
    }

    private static ByteBuffer normalize(ByteBuffer source, VertexFormat format, int count)
    {
        int stride = format.getVertexSize();
        int base = source.position();
        ByteBuffer copy = ByteBuffer.allocate(count * BakedBuffer.STRIDE).order(ByteOrder.nativeOrder());

        if (stride == BakedBuffer.STRIDE && BAKED_FORMAT.equals(format))
        {
            copy.put(0, source, base, count * BakedBuffer.STRIDE);

            return copy;
        }

        VertexFormatElement pos = format.getElement("Position");
        VertexFormatElement color = format.getElement("Color");
        VertexFormatElement uv = format.getElement("UV0");
        VertexFormatElement light = format.getElement("UV2");
        VertexFormatElement normal = format.getElement("Normal");

        if (pos == null || color == null || uv == null || light == null || normal == null)
        {
            return null;
        }

        int posOffset = pos.offset();
        int colorOffset = color.offset();
        int uvOffset = uv.offset();
        int lightOffset = light.offset();
        int normalOffset = normal.offset();

        for (int i = 0; i < count; i++)
        {
            int src = base + i * stride;
            int dst = i * BakedBuffer.STRIDE;

            copy.put(dst, source, src + posOffset, 12);
            copy.put(dst + 12, source, src + colorOffset, 4);
            copy.put(dst + 16, source, src + uvOffset, 8);
            copy.put(dst + 24, source, src + lightOffset, 4);
            copy.put(dst + 28, source, src + normalOffset, 4);
        }

        return copy;
    }

    private static void emitVertex(VertexConsumer out, float x, float y, float z, int r, int g, int b, int a,
        float u, float v, int overlay, int blockLight, int skyLight, float nx, float ny, float nz)
    {
        out.addVertex(x, y, z)
            .setColor(r, g, b, a)
            .setUv(u, v)
            .setOverlay(overlay)
            .setUv2(blockLight, skyLight)
            .setNormal(nx, ny, nz);
    }
}
