package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.forms.renderers.block.BlockMeshAdapter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Bakes the blocks and the fluids of a structure into a {@link BakedStructure}: each layer of the terrain is one mesh, with its blocks one after another. */
public final class StructureBaker
{
    private static final Direction[] DIRECTIONS = Direction.values();

    private StructureBaker()
    {}

    public static BakedStructure bake(StructureRenderData data, StructureRenderWorld world, boolean renderFluid)
    {
        List<BakedLayer> layers = new ArrayList<>();
        List<BlockGroup> groups = new ArrayList<>();
        Set<TextureAtlasSprite> sprites = new HashSet<>();

        ModelBlockRenderer modelRenderer = new ModelBlockRenderer(true, true, Minecraft.getInstance().getBlockColors());
        FluidRenderer fluidRenderer = new FluidRenderer(Minecraft.getInstance().getModelManager().getFluidStateModelSet());
        RandomSource random = RandomSource.create();
        PoseStack matrices = new PoseStack();

        for (Map.Entry<BlockPos, BlockState> e : data.getBlocks().entrySet())
        {
            collectSprites(sprites, world, e.getKey(), e.getValue(), random);
        }

        for (ChunkSectionLayer layer : ChunkSectionLayer.values())
        {
            BufferBuilder builder = beginBuffer(PrimitiveTopology.QUADS, BakedStructure.BAKED_FORMAT);

            for (Map.Entry<BlockPos, BlockState> e : data.getBlocks().entrySet())
            {
                BlockPos pos = e.getKey();
                BlockState state = e.getValue();
                FluidState fluid = state.getFluidState();

                if (renderFluid && !fluid.isEmpty())
                {
                    matrices.pushPose();
                    matrices.translate(pos.getX(), pos.getY(), pos.getZ());
                    fluidRenderer.tesselate(world, pos, (fluidLayer, x, y, z, quad, color, shade, light) ->
                    {
                        if (fluidLayer == layer)
                        {
                            BlockMeshAdapter.putFluidQuad(matrices, builder, x, y, z, quad, color, shade, light);
                        }
                    }, state, fluid);
                    matrices.popPose();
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

            groups.addAll(BlockGroup.split(layers.size(), copy, vertexCount, PrimitiveTopology.QUADS, layer.translucent()));
            layers.add(new BakedLayer(layer, copy, vertexCount));
        }

        return new BakedStructure(world, layers, groups, sprites);
    }

    private static void collectSprites(Set<TextureAtlasSprite> sprites, StructureRenderWorld world, BlockPos pos, BlockState state, RandomSource random)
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
                            sprites.add(quad.materialInfo().sprite());
                        }
                    }

                    for (BakedQuad quad : part.getQuads(null))
                    {
                        sprites.add(quad.materialInfo().sprite());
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
                    sprites.add(fluidModel.stillMaterial().sprite());
                }
                if (fluidModel.flowingMaterial() != null)
                {
                    sprites.add(fluidModel.flowingMaterial().sprite());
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
        ByteBuffer copy = normalize(built.vertexBuffer(), BakedStructure.BAKED_FORMAT, count);

        built.close();

        return new BakedBuffer(copy, count);
    }

    private static ByteBuffer normalize(ByteBuffer source, VertexFormat format, int count)
    {
        int stride = format.getVertexSize();
        int base = source.position();
        ByteBuffer copy = ByteBuffer.allocate(count * BakedBuffer.STRIDE).order(ByteOrder.nativeOrder());

        if (stride == BakedBuffer.STRIDE && BakedStructure.BAKED_FORMAT.equals(format))
        {
            copy.put(0, source, base, count * BakedBuffer.STRIDE);

            return copy;
        }

        VertexFormatElement position = format.getElement("Position");
        VertexFormatElement color = format.getElement("Color");
        VertexFormatElement uv = format.getElement("UV0");
        VertexFormatElement light = format.getElement("UV2");
        VertexFormatElement normal = format.getElement("Normal");

        if (position == null || color == null || uv == null || light == null || normal == null)
        {
            return null;
        }

        for (int i = 0; i < count; i++)
        {
            int src = base + i * stride;
            int dst = i * BakedBuffer.STRIDE;

            copy.put(dst, source, src + position.offset(), 12);
            copy.put(dst + 12, source, src + color.offset(), 4);
            copy.put(dst + 16, source, src + uv.offset(), 8);
            copy.put(dst + 24, source, src + light.offset(), 4);
            copy.put(dst + 28, source, src + normal.offset(), 4);
        }

        return copy;
    }
}
