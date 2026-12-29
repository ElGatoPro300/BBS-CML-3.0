package mchorse.bbs_mod.forms.structure;

import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BlockRenderLayer;
import net.minecraft.client.render.BlockRenderLayers;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.BlockModelPart;
import net.minecraft.client.render.model.BlockStateModel;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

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
        Set<Sprite> sprites = new HashSet<>();

        BlockRenderManager manager = MinecraftClient.getInstance().getBlockRenderManager();
        Random random = Random.create();
        MatrixStack matrices = new MatrixStack();
        TransformingVertexConsumer fluidConsumer = new TransformingVertexConsumer(new Matrix4f(), new Matrix3f());

        for (Map.Entry<BlockPos, BlockState> e : data.getBlocks().entrySet())
        {
            collectSprites(sprites, manager, world, e.getKey(), e.getValue(), random);
        }

        for (BlockRenderLayer layer : BlockRenderLayer.values())
        {
            BufferBuilder builder = beginBuffer(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL);

            for (Map.Entry<BlockPos, BlockState> e : data.getBlocks().entrySet())
            {
                BlockPos pos = e.getKey();
                BlockState state = e.getValue();
                FluidState fluid = state.getFluidState();

                if (renderFluid && !fluid.isEmpty() && BlockRenderLayers.getFluidLayer(fluid) == layer)
                {
                    fluidConsumer.target(builder, pos.getX() & ~15, pos.getY() & ~15, pos.getZ() & ~15);
                    manager.renderFluid(pos, world, fluidConsumer, state, fluid);
                }

                if (state.getRenderType() == BlockRenderType.MODEL && BlockRenderLayers.getBlockLayer(state) == layer)
                {
                    matrices.push();
                    matrices.translate(pos.getX(), pos.getY(), pos.getZ());
                    random.setSeed(state.getRenderingSeed(pos));
                    manager.renderBlock(state, pos, world, matrices, builder, true, manager.getModel(state).getParts(random));
                    matrices.pop();
                }
            }

            BakedBuffer baked = endAndNormalize(builder);

            if (baked == null || baked.data() == null)
            {
                continue;
            }

            ByteBuffer copy = baked.data();
            int vertexCount = baked.vertexCount();

            if (!layer.isTranslucent())
            {
                forceOpaque(copy, vertexCount);
            }

            groups.addAll(BlockGroup.split(layers.size(), copy, vertexCount, VertexFormat.DrawMode.QUADS, layer.isTranslucent()));
            layers.add(new BakedLayer(layer, copy, vertexCount));
        }

        return new BakedStructure(world, layers, groups, sprites);
    }

    private static void collectSprites(Set<Sprite> sprites, BlockRenderManager manager, StructureRenderWorld world, BlockPos pos, BlockState state, Random random)
    {
        if (state.getRenderType() == BlockRenderType.MODEL)
        {
            BlockStateModel model = manager.getModel(state);

            random.setSeed(state.getRenderingSeed(pos));

            for (BlockModelPart part : model.getParts(random))
            {
                for (Direction direction : DIRECTIONS)
                {
                    for (BakedQuad quad : part.getQuads(direction))
                    {
                        sprites.add(quad.sprite());
                    }
                }

                for (BakedQuad quad : part.getQuads(null))
                {
                    sprites.add(quad.sprite());
                }
            }
        }

        FluidState fluid = state.getFluidState();

        if (!fluid.isEmpty())
        {
            FluidRenderHandler handler = FluidRenderHandlerRegistry.INSTANCE.get(fluid.getFluid());

            if (handler != null)
            {
                for (Sprite sprite : handler.getFluidSprites(world, pos, fluid))
                {
                    if (sprite != null)
                    {
                        sprites.add(sprite);
                    }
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

    private static BufferBuilder beginBuffer(VertexFormat.DrawMode mode, VertexFormat format)
    {
        return Tessellator.getInstance().begin(mode, format);
    }

    private static BakedBuffer endAndNormalize(BufferBuilder builder)
    {
        BuiltBuffer built = builder.endNullable();

        if (built == null)
        {
            return null;
        }

        BuiltBuffer.DrawParameters parameters = built.getDrawParameters();
        int count = parameters.vertexCount();
        ByteBuffer copy = normalize(built.getBuffer(), parameters.format(), count);

        built.close();

        return new BakedBuffer(copy, count);
    }

    private static ByteBuffer normalize(ByteBuffer source, VertexFormat format, int count)
    {
        int stride = format.getVertexSize();
        int base = source.position();
        ByteBuffer copy = ByteBuffer.allocate(count * BakedBuffer.STRIDE).order(ByteOrder.nativeOrder());

        if (stride == BakedBuffer.STRIDE && VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL.equals(format))
        {
            copy.put(0, source, base, count * BakedBuffer.STRIDE);

            return copy;
        }

        int posOffset = format.getOffset(VertexFormatElement.POSITION);
        int colorOffset = format.getOffset(VertexFormatElement.COLOR);
        int uvOffset = format.getOffset(VertexFormatElement.UV0);
        int lightOffset = format.getOffset(VertexFormatElement.UV2);
        int normalOffset = format.getOffset(VertexFormatElement.NORMAL);

        if (posOffset < 0 || colorOffset < 0 || uvOffset < 0 || lightOffset < 0 || normalOffset < 0)
        {
            return null;
        }

        for (int i = 0; i < count; i++)
        {
            int src = base + i * stride;
            int dst = i * BakedBuffer.STRIDE;

            copy.put(dst, source, src + posOffset, 12);
            copy.put(dst + 12, source, src + colorOffset, 4);
            copy.put(dst + 16, source, src + uvOffset, 8);
            copy.put(dst + 24, source, src + lightOffset, 4);
            copy.put(dst + 28, source, src + normalOffset, 3);
        }

        return copy;
    }
}
