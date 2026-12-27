package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.renderers.block.BlockMeshAdapter;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineRecordedMesh;
import mchorse.bbs_mod.modifiers.geometry.CutQuads;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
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
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * BakedStructure
 *
 * Pre-tesselated structure mesh holding vertex buffers partitioned by RenderType.
 * Replayed efficiently each frame with custom matrix transformations and color tinting.
 */
public class BakedStructure
{
    /* Structures replay through entity shaders, which still require face normals in 26.2. */
    public static final VertexFormat BAKED_FORMAT = VertexFormat.builder(0)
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
    private final List<BlockGroup> groups = new ArrayList<>();
    private final Set<TextureAtlasSprite> sprites = new HashSet<>();
    private final StructureRenderWorld world;
    private final int generation;
    private BakedFaces faces;
    /** What is drawn instead of the layers while the geometry modifiers move their points, or {@code null}. */
    private BakedFaces.Moved moved;

    record BakedLayer(ChunkSectionLayer layer, ByteBuffer data, int vertexCount)
    {
        boolean isTranslucent()
        {
            return this.layer.translucent();
        }
    }

    /**
     * The vertices of one block cell inside one layer, used to draw a soft
     * structure back to front: the sort unit is the block, not the face.
     *
     * @param layer       index in {@link #layers}
     * @param first       first vertex in the layer buffer
     * @param count       vertex count
     * @param translucent whether the layer is a translucent one (glass, ...), which does not stamp depth
     * @param x           block center, structure space
     */
    private record BlockGroup(int layer, int first, int count, boolean translucent, float x, float y, float z)
    {}

    /**
     * The structure without the blocks a dissolve that does not follow the pose leaves out.
     *
     * @param buffer to have it in the graphics card, as it is the same in the next frame
     */
    record Cut(BakedStructure structure, StructureGpuBuffer buffer)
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

    /** How many vertices all the layers have. */
    int vertexCount()
    {
        int vertices = 0;

        for (BakedLayer baked : this.layers)
        {
            vertices += baked.vertexCount();
        }

        return vertices;
    }

    /** Whether there is something, and all of it is faces, as the blocks of the game are. */
    boolean isMadeOfQuads()
    {
        return !this.layers.isEmpty() && this.layers.stream().allMatch((baked) -> getEntityLayer(baked.isTranslucent()).primitiveTopology() == PrimitiveTopology.QUADS);
    }

    /**
     * @param eye from the structure to the eye
     * @return the blocks from the farthest to the nearest: the first vertex of each one and how many it has, with the layers one after another
     */
    int[] backToFront(Matrix4f eye)
    {
        int[] starts = new int[this.layers.size()];

        for (int i = 1; i < starts.length; i++)
        {
            starts[i] = starts[i - 1] + this.layers.get(i - 1).vertexCount();
        }

        List<BlockGroup> ordered = backToFront(this.groups, eye);
        int[] runs = new int[ordered.size() * 2];

        for (int i = 0; i < ordered.size(); i++)
        {
            BlockGroup group = ordered.get(i);

            runs[i * 2] = starts[group.layer()] + group.first();
            runs[i * 2 + 1] = group.count();
        }

        return runs;
    }

    /** @return the number of quads of the layers that are made of quads: the faces of the surface of the structure (the faces between two blocks are not baked) */
    public int quadCount()
    {
        int quads = 0;

        for (BakedLayer baked : this.layers)
        {
            quads += baked.vertexCount() / 4;
        }

        return quads;
    }

    /** @return the faces of the surface as the triangles the hull of the outline is made from, in the space of the structure */
    public OutlineRecordedMesh surface()
    {
        OutlineRecordedMesh mesh = new OutlineRecordedMesh();
        float[] corners = new float[OutlineRecordedMesh.CORNER * 4];

        for (BakedLayer baked : this.layers)
        {
            /* Leaves and glass let the background be seen */
            if (baked.layer() != ChunkSectionLayer.SOLID && baked.vertexCount() > 0)
            {
                mesh.seeThrough(true);
            }

            ByteBuffer buf = baked.data();

            for (int quad = 0; quad < baked.vertexCount() / 4; quad++)
            {
                for (int v = 0; v < 4; v++)
                {
                    int base = (quad * 4 + v) * BakedBuffer.STRIDE;
                    int at = v * OutlineRecordedMesh.CORNER;

                    corners[at] = buf.getFloat(base);
                    corners[at + 1] = buf.getFloat(base + 4);
                    corners[at + 2] = buf.getFloat(base + 8);
                    corners[at + 3] = buf.get(base + 28) / 127F;
                    corners[at + 4] = buf.get(base + 29) / 127F;
                    corners[at + 5] = buf.get(base + 30) / 127F;
                    corners[at + 6] = buf.getFloat(base + 16);
                    corners[at + 7] = buf.getFloat(base + 20);
                }

                mesh.quad(corners);
            }
        }

        /* The faces that two blocks share (a leaf against a leaf, a trunk against a leaf) are not on the surface of the whole: the outline has no lines there */
        return mesh.withoutSharedFaces();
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

            result.groups.addAll(groupByBlock(result.layers.size(), copy, vertexCount, layer.pipeline(false, false, false, false, null, false).getPrimitiveTopology(), layer.translucent()));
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

    /**
     * The layer a block layer is drawn with. The baked colors carry no shade of the faces (see {@link StructureLighting}): the layers of the entities shade them by their normal, and the ones of the
     * terrain do not.
     */
    public static RenderType getEntityLayer(boolean translucent)
    {
        return translucent ? Sheets.translucentItemSheet() : Sheets.cutoutBlockItemSheet();
    }

    /** Orders some blocks from the farthest to the nearest. Those at the same distance stay as they are, layer after layer, so solids come before cutouts and glass. */
    private static List<BlockGroup> backToFront(List<BlockGroup> groups, Matrix4f eye)
    {
        long[] keys = new long[groups.size()];
        Vector3f point = new Vector3f();

        /* The distance once for each block, and not in every comparison: the bits of a positive number are in the order of the numbers */
        for (int i = 0; i < keys.length; i++)
        {
            BlockGroup group = groups.get(i);
            float distance = eye.transformPosition(point.set(group.x(), group.y(), group.z())).lengthSquared();

            keys[i] = (long) (Integer.MAX_VALUE - Float.floatToIntBits(distance)) << 32 | i;
        }

        Arrays.sort(keys);

        List<BlockGroup> ordered = new ArrayList<>(keys.length);

        for (long key : keys)
        {
            ordered.add(groups.get((int) key));
        }

        return ordered;
    }

    public void render(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, int tint)
    {
        this.render(entry, consumers, contextLight, tint, false);
    }

    public void render(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, int tint, boolean picking)
    {
        this.render(entry, consumers, contextLight, tint, picking, StructureFilter.NONE);
    }

    List<BakedLayer> layers()
    {
        return this.layers;
    }

    Set<TextureAtlasSprite> sprites()
    {
        return this.sprites;
    }

    public boolean hasSkyOcclusion()
    {
        return this.world != null && this.world.hasSkyOcclusion();
    }

    /** Says where the faces go for a draw that comes later, see {@link CustomVertexConsumerProvider#foresee}. */
    public void trace(PoseStack.Pose entry, CustomVertexConsumerProvider consumers)
    {
        if (consumers.getStream() != null)
        {
            this.moving(entry, consumers, () -> {});
        }
    }

    private BakedFaces.Moved move(GeometryStream stream, BoneDeform deform)
    {
        if (this.faces == null)
        {
            this.faces = new BakedFaces(this.layers.stream().map((baked) -> getEntityLayer(baked.isTranslucent()).primitiveTopology() == PrimitiveTopology.QUADS ? new BakedBuffer(baked.data(), baked.vertexCount()) : null).toList());
        }

        BakedFaces.Moved moved = this.faces.run(deform);

        this.faces.note(stream, deform);

        return moved;
    }

    /** @return what a stream leaves of the structure, to be drawn without it, or {@code null} when it does more than leaving out blocks that are always the same */
    Cut cut(PoseStack.Pose entry, GeometryStream stream)
    {
        BoneDeform deform = this.isMadeOfQuads() ? stream.within(entry.pose()) : null;

        if (deform == null || !deform.isStill())
        {
            return null;
        }

        BakedFaces.Moved moved = this.move(stream, deform);

        if (moved.cut == null)
        {
            moved.cut = new Cut(this.with(moved), new StructureGpuBuffer());
        }

        return moved.cut;
    }

    private BakedStructure with(BakedFaces.Moved moved)
    {
        BakedStructure cut = new BakedStructure(this.world);

        cut.sprites.addAll(this.sprites);

        for (int i = 0; i < this.layers.size(); i++)
        {
            BakedBuffer left = moved.buffers().get(i);

            cut.layers.add(new BakedLayer(this.layers.get(i).layer(), left.data(), left.vertexCount()));
        }

        for (BlockGroup group : this.groups)
        {
            int first = moved.startOf(group.layer(), group.first());
            int count = moved.startOf(group.layer(), group.first() + group.count()) - first;

            if (count > 0)
            {
                Vector3f middle = moved.middle(group.layer(), group.first(), group.count());

                cut.groups.add(new BlockGroup(group.layer(), first, count, group.translucent(), middle.x, middle.y, middle.z));
            }
        }

        return cut;
    }

    /** Runs a draw of the structure with its points where the geometry modifiers leave them. All of them are moved at once here, and not one face after another by the provider. */
    private void moving(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, Runnable draw)
    {
        BoneDeform deform = consumers.getStream().within(entry.pose());
        BakedFaces.Moved previous = this.moved;

        this.moved = deform == null ? null : this.move(consumers.getStream(), deform);

        try
        {
            consumers.deforming(null, draw);
        }
        finally
        {
            this.moved = previous;
        }
    }

    public void render(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, int tint, boolean picking, StructureFilter filter)
    {
        if (consumers.getStream() != null)
        {
            this.moving(entry, consumers, () -> this.render(entry, consumers, contextLight, tint, picking, filter));

            return;
        }

        SodiumSpriteHook.markActive(this.sprites);

        if (filter != null && filter.isEmpty())
        {
            return;
        }

        Matrix4f pose = entry.pose();
        Matrix3f normalMatrix = entry.normal();
        int contextBlock = contextLight & 0xFFFF;
        int contextSky = (contextLight >> 16) & 0xFFFF;
        boolean skyOccluded = this.hasSkyOcclusion();

        if (filter != null && filter.isActive())
        {
            int total = this.groups.size();
            VertexConsumer[] layerConsumers = new VertexConsumer[this.layers.size()];

            for (int i = 0; i < total; i++)
            {
                BlockGroup group = this.groups.get(i);

                if (!filter.test(group.x(), group.y(), group.z(), i, total))
                {
                    continue;
                }

                int li = group.layer();
                BakedLayer baked = this.layers.get(li);
                VertexConsumer out = layerConsumers[li];

                if (out == null)
                {
                    out = consumers.getBuffer(getEntityLayer(baked.isTranslucent()));
                    layerConsumers[li] = out;
                }

                this.replay(out, li, pose, normalMatrix, contextBlock, contextSky, tint, picking, skyOccluded, group.first(), group.count());
            }

            return;
        }

        for (int i = 0; i < this.layers.size(); i++)
        {
            BakedLayer baked = this.layers.get(i);

            this.replay(consumers.getBuffer(getEntityLayer(baked.isTranslucent())), i, pose, normalMatrix, contextBlock, contextSky, tint, picking, skyOccluded, 0, baked.vertexCount());
        }
    }

    /**
     * Splits a layer buffer into the runs of quads that belong to one block cell.
     * A quad belongs to the cell its center is in, nudged against its normal so a
     * face on the cell boundary stays in its own block. Layers that are not made
     * of quads become one group around their center.
     */
    private static List<BlockGroup> groupByBlock(int layerIndex, ByteBuffer buf, int count, PrimitiveTopology mode, boolean translucent)
    {
        List<BlockGroup> out = new ArrayList<>();

        if (mode != PrimitiveTopology.QUADS)
        {
            float x = 0F;
            float y = 0F;
            float z = 0F;

            for (int i = 0; i < count; i++)
            {
                x += buf.getFloat(i * BakedBuffer.STRIDE);
                y += buf.getFloat(i * BakedBuffer.STRIDE + 4);
                z += buf.getFloat(i * BakedBuffer.STRIDE + 8);
            }

            out.add(new BlockGroup(layerIndex, 0, count, translucent, x / count, y / count, z / count));

            return out;
        }

        int firstOfGroup = 0;
        long currentCell = Long.MIN_VALUE;
        float cx = 0F;
        float cy = 0F;
        float cz = 0F;

        for (int quad = 0; quad < count / 4; quad++)
        {
            int base = quad * 4 * BakedBuffer.STRIDE;
            float x = 0F;
            float y = 0F;
            float z = 0F;

            for (int v = 0; v < 4; v++)
            {
                x += buf.getFloat(base + v * BakedBuffer.STRIDE) / 4F;
                y += buf.getFloat(base + v * BakedBuffer.STRIDE + 4) / 4F;
                z += buf.getFloat(base + v * BakedBuffer.STRIDE + 8) / 4F;
            }

            x -= buf.get(base + 28) / 127F * 0.01F;
            y -= buf.get(base + 29) / 127F * 0.01F;
            z -= buf.get(base + 30) / 127F * 0.01F;

            int bx = (int) Math.floor(x);
            int by = (int) Math.floor(y);
            int bz = (int) Math.floor(z);
            long cell = BlockPos.asLong(bx, by, bz);

            if (cell != currentCell)
            {
                if (currentCell != Long.MIN_VALUE)
                {
                    out.add(new BlockGroup(layerIndex, firstOfGroup, quad * 4 - firstOfGroup, translucent, cx, cy, cz));
                }

                firstOfGroup = quad * 4;
                currentCell = cell;
                cx = bx + 0.5F;
                cy = by + 0.5F;
                cz = bz + 0.5F;
            }
        }

        if (currentCell != Long.MIN_VALUE)
        {
            out.add(new BlockGroup(layerIndex, firstOfGroup, count - firstOfGroup, translucent, cx, cy, cz));
        }

        return out;
    }

    /**
     * Draws the structure for the soft transparency queue: the layers are the ones of
     * the opaque structure (a hijack hook turns blending on for all of them), the
     * blocks are sorted back to front by their eye-space distance, and with
     * {@code stamp} only the solid blocks are drawn, unsorted, for the depth stamp.
     *
     * @param view the model-view matrix the draw is made with
     */
    public void renderSoft(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, int tint, Matrix4f view, boolean stamp)
    {
        this.renderSoft(entry, consumers, contextLight, tint, view, stamp, StructureFilter.NONE);
    }

    public void renderSoft(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, int tint, Matrix4f view, boolean stamp, StructureFilter filter)
    {
        if (consumers.getStream() != null)
        {
            this.moving(entry, consumers, () -> this.renderSoft(entry, consumers, contextLight, tint, view, stamp, filter));

            return;
        }

        SodiumSpriteHook.markActive(this.sprites);

        if (filter != null && filter.isEmpty())
        {
            return;
        }

        Matrix4f pose = entry.pose();
        Matrix3f normalMatrix = entry.normal();
        int contextBlock = contextLight & 0xFFFF;
        int contextSky = (contextLight >> 16) & 0xFFFF;
        boolean skyOccluded = this.hasSkyOcclusion();
        List<BlockGroup> ordered = new ArrayList<>();
        int total = this.groups.size();

        for (int i = 0; i < total; i++)
        {
            BlockGroup group = this.groups.get(i);

            if ((stamp && group.translucent()) || (filter != null && filter.isActive() && !filter.test(group.x(), group.y(), group.z(), i, total)))
            {
                continue;
            }

            Vector3f middle = this.moved == null || stamp || this.moved.buffers().get(group.layer()) == null ? null : this.moved.middle(group.layer(), group.first(), group.count());

            ordered.add(middle == null ? group : new BlockGroup(group.layer(), group.first(), group.count(), group.translucent(), middle.x, middle.y, middle.z));
        }

        if (!stamp)
        {
            ordered = backToFront(ordered, new Matrix4f(view).mul(pose));
        }

        RenderType current = null;
        VertexConsumer out = null;

        for (BlockGroup group : ordered)
        {
            RenderType target = getEntityLayer(group.translucent());

            /* The sorted order crosses layers, so a buffer is drawn before the next layer starts. */
            if (target != current)
            {
                if (current != null)
                {
                    consumers.endBatch();
                }

                out = consumers.getBuffer(target);
                current = target;
            }

            this.replay(out, group.layer(), pose, normalMatrix, contextBlock, contextSky, tint, false, skyOccluded, group.first(), group.count());
        }
    }

    public void renderOverlay(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, float strength)
    {
        if (consumers.getStream() != null)
        {
            this.moving(entry, consumers, () -> this.renderOverlay(entry, consumers, contextLight, strength));

            return;
        }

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

        boolean skyOccluded = this.hasSkyOcclusion();

        for (int i = 0; i < this.layers.size(); i++)
        {
            this.replay(out, i, pose, normalMatrix, contextBlock, contextSky, tint, false, skyOccluded, 0, this.layers.get(i).vertexCount());
        }
    }

    /** Where a vertex would be drawn if nothing moved it. */
    private Vector3f corner(int layer, int vertex, Matrix4f pose)
    {
        ByteBuffer data = this.layers.get(layer).data();
        int at = vertex * BakedBuffer.STRIDE;

        return pose.transformPosition(new Vector3f(data.getFloat(at), data.getFloat(at + 4), data.getFloat(at + 8)));
    }

    /** Draws some whole quads of a layer. */
    private void replay(VertexConsumer out, int layer, Matrix4f pose, Matrix3f normalMatrix, int contextBlock, int contextSky, int tint, boolean picking, boolean skyOccluded, int first, int count)
    {
        BakedBuffer now = this.moved == null ? null : this.moved.buffers().get(layer);
        int start = now == null ? first : this.moved.startOf(layer, first);
        int end = now == null ? first + count : this.moved.startOf(layer, first + count);
        CutQuads cuts = now == null ? null : CutQuads.of(CustomVertexConsumerProvider.lastLayer());

        for (int quad = first; cuts != null && quad < first + count; quad += 4)
        {
            cuts.quad(this.corner(layer, quad, pose), this.corner(layer, quad + 1, pose), this.corner(layer, quad + 2, pose), this.corner(layer, quad + 3, pose));
            cuts.pieces((this.moved.startOf(layer, quad + 4) - this.moved.startOf(layer, quad)) / 4);
        }

        replay(out, now == null ? this.layers.get(layer).data() : now.data(), pose, normalMatrix, contextBlock, contextSky, tint, picking, skyOccluded, start, end - start);
    }

    private static void replay(VertexConsumer out, ByteBuffer buf, Matrix4f pose, Matrix3f normalMatrix, int contextBlock, int contextSky, int tint, boolean picking, boolean skyOccluded, int first, int count)
    {
        Vector4f position = new Vector4f();
        Vector3f normal = new Vector3f();

        int tintA = tint >>> 24;
        int tintR = (tint >> 16) & 0xFF;
        int tintG = (tint >> 8) & 0xFF;
        int tintB = tint & 0xFF;

        for (int i = first; i < first + count; i++)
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

            int bakedLight = buf.getInt(base + 24);
            int bakedBlock = bakedLight & 0xFFFF;
            int bakedSky = (bakedLight >>> 16) & 0xFFFF;

            normal.set(buf.get(base + 28) / 127F, buf.get(base + 29) / 127F, buf.get(base + 30) / 127F);
            normalMatrix.transform(normal);

            int lightU = picking ? 0 : Math.max(bakedBlock, contextBlock);
            int lightV = picking ? 0 : (skyOccluded ? Math.min(bakedSky, contextSky) : contextSky);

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
        ByteBuffer copy = normalize(built.vertexBuffer(), BAKED_FORMAT, count);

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
