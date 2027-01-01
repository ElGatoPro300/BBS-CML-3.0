package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.platform.BuiltMesh;
import mchorse.bbs_mod.platform.Meshes;
import mchorse.bbs_mod.platform.VertexElements;

import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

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

        BlockRenderDispatcher manager = Minecraft.getInstance().getBlockRenderer();
        RandomSource random = RandomSource.create();
        PoseStack matrices = new PoseStack();
        TransformingVertexConsumer fluidConsumer = new TransformingVertexConsumer(new Matrix4f(), new Matrix3f());

        for (Map.Entry<BlockPos, BlockState> e : data.getBlocks().entrySet())
        {
            collectSprites(sprites, manager, world, e.getKey(), e.getValue(), random);
        }

        for (RenderType layer : RenderType.chunkBufferLayers())
        {
            BufferBuilder builder = beginBuffer(layer.mode(), layer.format());

            for (Map.Entry<BlockPos, BlockState> e : data.getBlocks().entrySet())
            {
                BlockPos pos = e.getKey();
                BlockState state = e.getValue();
                FluidState fluid = state.getFluidState();

                if (renderFluid && !fluid.isEmpty() && ItemBlockRenderTypes.getRenderLayer(fluid) == layer)
                {
                    fluidConsumer.target(builder, pos.getX() & ~15, pos.getY() & ~15, pos.getZ() & ~15);
                    manager.renderLiquid(pos, world, fluidConsumer, state, fluid);
                }

                if (state.getRenderShape() == RenderShape.MODEL && ItemBlockRenderTypes.getChunkRenderType(state) == layer)
                {
                    matrices.pushPose();
                    matrices.translate(pos.getX(), pos.getY(), pos.getZ());
                    manager.renderBatched(state, pos, world, matrices, builder, true, random);
                    matrices.popPose();
                }
            }

            BakedBuffer baked = endAndNormalize(builder);

            if (baked == null || baked.data() == null)
            {
                continue;
            }

            ByteBuffer copy = baked.data();
            int vertexCount = baked.vertexCount();

            if (!BakedLayer.isTranslucent(layer))
            {
                forceOpaque(copy, vertexCount);
            }

            groups.addAll(BlockGroup.split(layers.size(), copy, vertexCount, layer.mode(), BakedLayer.isTranslucent(layer)));
            layers.add(new BakedLayer(layer, copy, vertexCount));
        }

        return new BakedStructure(world, layers, groups, sprites);
    }

    private static void collectSprites(Set<TextureAtlasSprite> sprites, BlockRenderDispatcher manager, StructureRenderWorld world, BlockPos pos, BlockState state, RandomSource random)
    {
        if (state.getRenderShape() == RenderShape.MODEL)
        {
            BakedModel model = manager.getBlockModel(state);

            random.setSeed(state.getSeed(pos));

            for (Direction direction : DIRECTIONS)
            {
                for (BakedQuad quad : model.getQuads(state, direction, random))
                {
                    sprites.add(quad.getSprite());
                }
            }

            for (BakedQuad quad : model.getQuads(state, null, random))
            {
                sprites.add(quad.getSprite());
            }
        }

        FluidState fluid = state.getFluidState();

        if (!fluid.isEmpty())
        {
            FluidRenderHandler handler = FluidRenderHandlerRegistry.INSTANCE.get(fluid.getType());

            if (handler != null)
            {
                for (TextureAtlasSprite sprite : handler.getFluidSprites(world, pos, fluid))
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

    private static BufferBuilder beginBuffer(VertexFormat.Mode mode, VertexFormat format)
    {
        return Meshes.begin(mode, format);
    }

    private static BakedBuffer endAndNormalize(BufferBuilder builder)
    {
        BuiltMesh built = Meshes.build(builder);

        if (built == null)
        {
            return null;
        }

        int count = built.vertexCount();
        ByteBuffer copy = normalize(built.vertexBuffer(), built.format(), count);

        built.close();

        return new BakedBuffer(copy, count);
    }

    /** The vertices in the format of the baked buffers, or {@code null} when the one they are in lacks something of it. */
    public static ByteBuffer normalize(ByteBuffer source, VertexFormat format, int count)
    {
        int stride = format.getVertexSize();
        int base = source.position();
        ByteBuffer copy = ByteBuffer.allocate(count * BakedBuffer.STRIDE).order(ByteOrder.nativeOrder());

        if (stride == BakedBuffer.STRIDE && DefaultVertexFormat.BLOCK.equals(format))
        {
            copy.put(0, source, base, count * BakedBuffer.STRIDE);

            return copy;
        }

        int posOffset = VertexElements.offset(format, VertexElements.POSITION);
        int colorOffset = VertexElements.offset(format, VertexElements.COLOR);
        int uvOffset = VertexElements.offset(format, VertexElements.UV0);
        int lightOffset = VertexElements.offset(format, VertexElements.UV2);
        int normalOffset = VertexElements.offset(format, VertexElements.NORMAL);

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
