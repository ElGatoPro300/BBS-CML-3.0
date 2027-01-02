package mchorse.bbs_mod.forms.renderers.block;

import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.forms.utils.BlockGridLayout;
import mchorse.bbs_mod.forms.structure.BakedBuffer;
import mchorse.bbs_mod.forms.structure.BakedFaces;
import mchorse.bbs_mod.forms.structure.BakedRounding;
import mchorse.bbs_mod.forms.structure.BakedStructure;
import mchorse.bbs_mod.forms.structure.StructureLighting;
import mchorse.bbs_mod.forms.structure.StructureRenderWorld;
import mchorse.bbs_mod.forms.structure.TransformingVertexConsumer;
import mchorse.bbs_mod.modifiers.bevel.EdgeAmount;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import org.jetbrains.annotations.Nullable;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Pre-tessellated, face-culled mesh cache for a repeated {@link mchorse.bbs_mod.forms.forms.BlockForm}.
 * Re-bakes only when block state, biome, fluid flag, or {@link BlockGridLayout} changes,
 * culling internal faces between touching cells for high performance even on large volumes.
 */
public class BakedBlockGrid
{
    private BlockState cachedState;
    private String cachedBiome;
    private boolean cachedRenderFluid;
    private BlockGridLayout cachedLayout;

    private BakedBuffer blockMesh;
    private BakedBuffer fluidMesh;
    private RenderType blockLayer;
    private BakedFaces faces;
    /** The same with its edges rounded, as they were asked for last, or {@code null}. */
    private Rounded rounded;

    /** @param mesh {@code null} when there is none */
    private record Rounded(float radius, int segments, BakedBuffer mesh, BakedFaces faces)
    {}

    public void draw(
        BlockState state,
        String biomeId,
        boolean renderFluid,
        BlockGridLayout layout,
        PoseStack matrices,
        CustomVertexConsumerProvider consumers,
        int light,
        int overlay
    )
    {
        this.ensureBaked(state, biomeId, renderFluid, layout);

        EdgeAmount edges = consumers.getRounding();
        BakedBuffer mesh = this.blockMesh;

        if (edges != null && mesh != null)
        {
            if (this.rounded == null || this.rounded.radius() != edges.radius() || this.rounded.segments() != edges.segments())
            {
                BakedBuffer made = BakedRounding.of(List.of(mesh), edges.radius(), edges.segments()).buffers().get(0);

                this.rounded = new Rounded(edges.radius(), edges.segments(), made, new BakedFaces(Arrays.asList(made, this.fluidMesh)));
            }

            mesh = this.rounded.mesh();
        }

        BakedBuffer blocks = mesh;

        /* The blocks have their edges already, and the fluids have none */
        consumers.rounding(null, () -> this.draw(blocks, edges != null && blocks != null, matrices, consumers, light, overlay));
    }

    private void draw(BakedBuffer blocks, boolean rounded, PoseStack matrices, CustomVertexConsumerProvider consumers, int light, int overlay)
    {
        GeometryStream stream = consumers.getStream();
        BoneDeform deform = stream == null ? null : stream.within(matrices.last().pose());

        if (deform == null)
        {
            this.draw(blocks, this.fluidMesh, matrices.last(), consumers, light, overlay);

            return;
        }

        if (!rounded && this.faces == null)
        {
            this.faces = new BakedFaces(Arrays.asList(this.blockMesh, this.fluidMesh));
        }

        /* All of them are moved at once, and not one face after another by the provider */
        BakedFaces.Holed holed = (rounded ? this.rounded.faces() : this.faces).drawn(stream, deform, !consumers.isTracing() && Holes.areSupportedByBlocks());

        consumers.holed(holed.holes(), () -> this.drawHoled(holed, matrices.last(), consumers, light, overlay));
    }

    private void drawHoled(BakedFaces.Holed holed, PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int light, int overlay)
    {
        List<BakedBuffer> buffers = holed.faces().buffers();

        this.draw(buffers.get(0), holed.faces().spotsOf(0), this.blockLayer, holed.holes(), entry, consumers, light, overlay);
        this.draw(buffers.get(1), holed.faces().spotsOf(1), Sheets.translucentBlockItemSheet(), holed.holes(), entry, consumers, light, overlay);
    }

    /** @return how many faces the blocks have */
    public int faceCount(BlockState state, String biomeId, boolean renderFluid, BlockGridLayout layout)
    {
        this.ensureBaked(state, biomeId, renderFluid, layout);

        return ((this.blockMesh == null ? 0 : this.blockMesh.vertexCount()) + (this.fluidMesh == null ? 0 : this.fluidMesh.vertexCount())) / 4;
    }

    private void draw(BakedBuffer blocks, BakedBuffer fluids, PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int light, int overlay)
    {
        this.draw(blocks, null, this.blockLayer, null, entry, consumers, light, overlay);
        this.draw(fluids, null, Sheets.translucentBlockItemSheet(), null, entry, consumers, light, overlay);
    }

    /** @param spots where each vertex is on the picture of {@code holes}, or {@code null} for no holes */
    private void draw(BakedBuffer faces, int[] spots, RenderType layer, Holes holes, PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int light, int overlay)
    {
        if (faces == null || faces.data() == null || faces.vertexCount() == 0)
        {
            return;
        }

        VertexConsumer out = consumers.getBuffer(layer);

        if (spots != null && !consumers.isTracing())
        {
            HoleBatch.hold(CustomVertexConsumerProvider.lastLayer(), holes);
        }

        replay(out, faces, entry.pose(), entry.normal(), light & 0xFFFF, (light >>> 16) & 0xFFFF, overlay, spots);
    }

    public void reset()
    {
        this.cachedState = null;
        this.cachedBiome = null;
        this.cachedLayout = null;
        this.blockMesh = null;
        this.fluidMesh = null;
        this.faces = null;
        this.rounded = null;
        this.blockLayer = null;
    }

    private void ensureBaked(BlockState state, String biomeId, boolean renderFluid, BlockGridLayout layout)
    {
        if (Objects.equals(this.cachedState, state)
            && Objects.equals(this.cachedBiome, biomeId)
            && this.cachedRenderFluid == renderFluid
            && Objects.equals(this.cachedLayout, layout))
        {
            return;
        }

        this.cachedState = state;
        this.cachedBiome = biomeId;
        this.cachedRenderFluid = renderFluid;
        this.cachedLayout = layout;
        this.blockMesh = null;
        this.fluidMesh = null;
        this.faces = null;
        this.rounded = null;
        this.blockLayer = BakedStructure.getEntityLayer(ItemBlockRenderTypes.getChunkRenderType(state).sortOnUpload());

        BlockRenderDispatcher manager = Minecraft.getInstance().getBlockRenderer();
        GridRenderView view = new GridRenderView(state, biomeId, layout);
        boolean cull = layout.hasTouchingNeighbors();
        boolean skipInterior = cull && !layout.hollow && state.isSolidRender();

        if (state.getRenderShape() == RenderShape.MODEL)
        {
            this.blockMesh = bakeBlocks(manager, view, state, layout, cull, skipInterior);
        }

        FluidState fluid = state.getFluidState();

        if (renderFluid && !fluid.isEmpty())
        {
            this.fluidMesh = bakeFluids(manager, view, state, fluid, layout, cull);
        }
    }

    private static BakedBuffer bakeBlocks(
        BlockRenderDispatcher manager,
        GridRenderView view,
        BlockState state,
        BlockGridLayout layout,
        boolean cull,
        boolean skipInterior
    )
    {
        BlockStateModel model = manager.getBlockModel(state);
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        PoseStack stack = new PoseStack();
        RandomSource random = RandomSource.create();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int y = 0; y < layout.repeatY; y++)
        {
            for (int z = 0; z < layout.repeatZ; z++)
            {
                for (int x = 0; x < layout.repeatX; x++)
                {
                    if (!layout.isOccupied(x, y, z))
                    {
                        continue;
                    }

                    if (skipInterior && !layout.isShellCell(x, y, z))
                    {
                        continue;
                    }

                    pos.set(x, y, z);

                    long seed = layout.random ? state.getSeed(pos) : 42L;

                    random.setSeed(seed);
                    stack.pushPose();
                    stack.translate(layout.cellOffset(x), layout.cellOffset(y), layout.cellOffset(z));
                    manager.getModelRenderer().tesselateBlock(view, model.collectParts(random), state, cull ? pos : BlockPos.ZERO, stack, builder, cull, OverlayTexture.NO_OVERLAY);
                    stack.popPose();
                }
            }
        }

        return endAndNormalize(builder);
    }

    private static BakedBuffer bakeFluids(
        BlockRenderDispatcher manager,
        GridRenderView view,
        BlockState state,
        FluidState fluid,
        BlockGridLayout layout,
        boolean cull
    )
    {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        TransformingVertexConsumer consumer = new TransformingVertexConsumer(new Matrix4f(), new Matrix3f());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int y = 0; y < layout.repeatY; y++)
        {
            for (int z = 0; z < layout.repeatZ; z++)
            {
                for (int x = 0; x < layout.repeatX; x++)
                {
                    if (!layout.isOccupied(x, y, z))
                    {
                        continue;
                    }

                    if (cull)
                    {
                        pos.set(x, y, z);
                        consumer.target(builder, x & ~15, y & ~15, z & ~15);
                        manager.renderLiquid(pos, view, consumer, state, fluid);
                    }
                    else
                    {
                        consumer.target(builder, layout.cellOffset(x), layout.cellOffset(y), layout.cellOffset(z));
                        manager.renderLiquid(BlockPos.ZERO, view, consumer, state, fluid);
                    }
                }
            }
        }

        return endAndNormalize(builder);
    }

    private static void replay(
        VertexConsumer out,
        BakedBuffer baked,
        Matrix4f pose,
        Matrix3f normalMatrix,
        int blockLight,
        int skyLight,
        int overlay,
        int[] spots
    )
    {
        Vector4f position = new Vector4f();
        Vector3f normal = new Vector3f();
        ByteBuffer buf = baked.data();
        int count = baked.vertexCount();

        for (int i = 0; i < count; i++)
        {
            int base = i * BakedBuffer.STRIDE;

            position.set(buf.getFloat(base), buf.getFloat(base + 4), buf.getFloat(base + 8), 1F);
            pose.transform(position);

            int r = buf.get(base + 12) & 0xFF;
            int g = buf.get(base + 13) & 0xFF;
            int b = buf.get(base + 14) & 0xFF;
            int a = buf.get(base + 15) & 0xFF;
            float u = buf.getFloat(base + 16);
            float v = buf.getFloat(base + 20);

            normal.set(buf.get(base + 28) / 127F, buf.get(base + 29) / 127F, buf.get(base + 30) / 127F);
            normalMatrix.transform(normal);

            out.addVertex(position.x, position.y, position.z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(spots == null ? overlay : spots[i])
                .setUv2(blockLight, skyLight)
                .setNormal(normal.x, normal.y, normal.z);
        }
    }

    private static BakedBuffer endAndNormalize(BufferBuilder builder)
    {
        MeshData built = builder.build();

        if (built == null)
        {
            return null;
        }

        MeshData.DrawState params = built.drawState();
        int count = params.vertexCount();
        VertexFormat format = params.format();
        int stride = format.getVertexSize();
        ByteBuffer source = built.vertexBuffer();
        int base = source.position();
        ByteBuffer copy = ByteBuffer.allocate(count * BakedBuffer.STRIDE).order(ByteOrder.nativeOrder());

        if (stride == BakedBuffer.STRIDE && DefaultVertexFormat.BLOCK.equals(format))
        {
            copy.put(0, source, base, count * BakedBuffer.STRIDE);
        }
        else
        {
            int posOff = format.getOffset(VertexFormatElement.POSITION);
            int colOff = format.getOffset(VertexFormatElement.COLOR);
            int uvOff = format.getOffset(VertexFormatElement.UV0);
            int lightOff = format.getOffset(VertexFormatElement.UV2);
            int normOff = format.getOffset(VertexFormatElement.NORMAL);

            if (posOff < 0 || colOff < 0 || uvOff < 0 || lightOff < 0 || normOff < 0)
            {
                built.close();

                return null;
            }

            for (int i = 0; i < count; i++)
            {
                int src = base + i * stride;
                int dst = i * BakedBuffer.STRIDE;

                copy.put(dst, source, src + posOff, 12);
                copy.put(dst + 12, source, src + colOff, 4);
                copy.put(dst + 16, source, src + uvOff, 8);
                copy.put(dst + 24, source, src + lightOff, 4);
                copy.put(dst + 28, source, src + normOff, 3);
            }
        }

        built.close();

        return new BakedBuffer(copy, count);
    }

    /**
     * O(1) virtual {@link BlockAndTintGetter} backed directly by {@link BlockGridLayout}
     * so vanilla face culling and AO resolve touching neighbors without allocating a map.
     */
    private static final class GridRenderView implements BlockAndTintGetter
    {
        private final BlockState state;
        private final Biome biome;
        private final BlockGridLayout layout;
        private final boolean touching;
        private final LevelLightEngine lighting;

        private GridRenderView(BlockState state, String biomeId, BlockGridLayout layout)
        {
            this.state = state;
            this.biome = StructureRenderWorld.resolveBiome(biomeId);
            this.layout = layout;
            this.touching = layout.hasTouchingNeighbors();
            this.lighting = new LevelLightEngine(new LightChunkGetter()
            {
                @Nullable
                @Override
                public LightChunk getChunkForLighting(int chunkX, int chunkZ)
                {
                    return null;
                }

                @Override
                public BlockGetter getLevel()
                {
                    return GridRenderView.this;
                }
            }, false, false);
        }

        @Override
        public float getShade(Direction direction, boolean shaded)
        {
            return StructureLighting.getBrightness(direction, shaded);
        }

        @Override
        public LevelLightEngine getLightEngine()
        {
            return this.lighting;
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver colorResolver)
        {
            return this.biome == null ? -1 : colorResolver.getColor(this.biome, pos.getX(), pos.getZ());
        }

        @Override
        public int getBrightness(LightLayer type, BlockPos pos)
        {
            return 15;
        }

        @Nullable
        @Override
        public BlockEntity getBlockEntity(BlockPos pos)
        {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos)
        {
            if (!this.touching)
            {
                return BlockPos.ZERO.equals(pos) ? this.state : Blocks.AIR.defaultBlockState();
            }

            return this.layout.isOccupied(pos.getX(), pos.getY(), pos.getZ()) ? this.state : Blocks.AIR.defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos)
        {
            BlockState s = this.getBlockState(pos);

            return s.isAir() ? Fluids.EMPTY.defaultFluidState() : s.getFluidState();
        }

        @Override
        public int getHeight()
        {
            return Math.max(16, this.layout.repeatY);
        }

        @Override
        public int getMinY()
        {
            return 0;
        }
    }
}
