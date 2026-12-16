package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.renderers.block.BlockMeshAdapter;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineRecordedMesh;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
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
import java.util.Comparator;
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

    record BakedLayer(ChunkSectionLayer layer, ByteBuffer data, int vertexCount)
    {}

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

    private BakedStructure(StructureRenderWorld world)
    {
        this.world = world;
        this.generation = globalGeneration;
    }

    public static void invalidateAll()
    {
        globalGeneration += 1;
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

            result.groups.addAll(groupByBlock(result.layers.size(), copy, vertexCount, layer.pipeline(false, false, false, false, OitStage.DEPTH_BOUNDS, false).getPrimitiveTopology(), layer.translucent()));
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

    public static RenderType getEntityLayer(ChunkSectionLayer blockLayer)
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
        this.render(entry, consumers, contextLight, tint, picking, false);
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

    static boolean isTranslucentLayer(ChunkSectionLayer layer)
    {
        return layer.translucent();
    }

    /** @param entityLayers whether the entity layers are used even without a shader pack, which the BBS model shader of the colour effects takes */
    public void render(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, int tint, boolean picking, boolean entityLayers)
    {
        this.render(entry, consumers, contextLight, tint, picking, entityLayers, StructureFilter.NONE);
    }

    public void render(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, int tint, boolean picking, boolean entityLayers, StructureFilter filter)
    {
        SodiumSpriteHook.markActive(this.sprites);

        if (filter != null && filter.isEmpty())
        {
            return;
        }

        Matrix4f pose = entry.pose();
        Matrix3f normalMatrix = entry.normal();
        int contextBlock = contextLight & 0xFFFF;
        int contextSky = (contextLight >> 16) & 0xFFFF;
        boolean shaders = usesEntityLayers() || entityLayers;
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
                    out = consumers.getBuffer(resolveTargetLayer(baked.layer(), shaders, picking));
                    layerConsumers[li] = out;
                }

                replay(out, baked, pose, normalMatrix, contextBlock, contextSky, tint, picking, skyOccluded, group.first(), group.count());
            }

            return;
        }

        for (BakedLayer baked : this.layers)
        {
            RenderType target = resolveTargetLayer(baked.layer(), shaders, picking);

            replay(consumers.getBuffer(target), baked, pose, normalMatrix, contextBlock, contextSky, tint, picking, skyOccluded, 0, baked.vertexCount());
        }
    }

    private static RenderType resolveTargetLayer(ChunkSectionLayer blockLayer, boolean shaders, boolean picking)
    {
        if (shaders || picking)
        {
            return getEntityLayer(blockLayer);
        }

        return getBlockLayer(blockLayer);
    }

    /** Baked vertex colors already contain face shading; vanilla block layers only add the lightmap. */
    static RenderType getBlockLayer(ChunkSectionLayer blockLayer)
    {
        if (blockLayer.translucent())
        {
            return RenderTypes.translucentMovingBlock();
        }

        return blockLayer == ChunkSectionLayer.SOLID ? RenderTypes.solidMovingBlock() : RenderTypes.cutoutMovingBlock();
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
     * Draws the structure for the soft transparency queue: the layers are chosen by
     * {@link #softTarget} (a hijack hook turns blending on for all of them), the
     * blocks are sorted back to front by their eye-space distance, and with
     * {@code stamp} only the solid blocks are drawn, unsorted, for the depth stamp.
     *
     * @param view the model-view matrix the draw is made with
     */
    public void renderSoft(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, int tint, Matrix4f view, boolean stamp)
    {
        this.renderSoft(entry, consumers, contextLight, tint, view, stamp, false);
    }

    /** @param entityLayers whether the entity layers are used even without a shader pack (see {@link #render}) */
    public void renderSoft(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, int tint, Matrix4f view, boolean stamp, boolean entityLayers)
    {
        this.renderSoft(entry, consumers, contextLight, tint, view, stamp, entityLayers, StructureFilter.NONE);
    }

    public void renderSoft(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, int tint, Matrix4f view, boolean stamp, boolean entityLayers, StructureFilter filter)
    {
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

            ordered.add(group);
        }

        if (!stamp)
        {
            Matrix4f eye = new Matrix4f(view).mul(pose);
            Vector3f point = new Vector3f();

            /* Farther first; equal distances keep the layer order, so solids come before cutouts and glass. */
            ordered.sort(Comparator
                .comparingDouble((BlockGroup group) -> -eye.transformPosition(point.set(group.x(), group.y(), group.z())).lengthSquared())
                .thenComparingInt(BlockGroup::layer));
        }

        RenderType current = null;
        VertexConsumer out = null;

        for (BlockGroup group : ordered)
        {
            RenderType target = softTarget(this.layers.get(group.layer()).layer(), entityLayers);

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

            replay(out, this.layers.get(group.layer()), pose, normalMatrix, contextBlock, contextSky, tint, false, skyOccluded, group.first(), group.count());
        }
    }

    /**
     * The layer a block layer is drawn with while the structure is soft. The lighting must stay the one of the
     * opaque structure, so only the alpha changes: the entity translucent layer would shade a block by its normal
     * on top of the shade its vertex colours already carry, and darken it.
     * <ul>
     *     <li>With Iris, solid and cutout blocks use the entity cutout layer the opaque structure uses (it only
     *     discards below 10 % alpha, and blending is turned on by the draw).</li>
     *     <li>Without Iris, solid blocks keep the terrain solid layer; cutout blocks (leaves) use the terrain
     *     translucent layer, because the terrain cutout one discards them below half opacity.</li>
     *     <li>Translucent blocks (glass) use the entity translucent layer, as the opaque structure does.</li>
     * </ul>
     */
    private static RenderType softTarget(ChunkSectionLayer blockLayer, boolean entityLayers)
    {
        if (usesEntityLayers() || entityLayers)
        {
            return getEntityLayer(blockLayer);
        }

        /* Fading cutout blocks must keep their baked lighting without the cutout alpha threshold. */
        return blockLayer == ChunkSectionLayer.SOLID ? RenderTypes.solidMovingBlock() : RenderTypes.translucentMovingBlock();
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

        boolean skyOccluded = this.hasSkyOcclusion();

        for (BakedLayer baked : this.layers)
        {
            replay(out, baked, pose, normalMatrix, contextBlock, contextSky, tint, false, skyOccluded, 0, baked.vertexCount());
        }
    }

    private static void replay(VertexConsumer out, BakedLayer baked, Matrix4f pose, Matrix3f normalMatrix, int contextBlock, int contextSky, int tint, boolean picking, boolean skyOccluded, int first, int count)
    {
        Vector4f position = new Vector4f();
        Vector3f normal = new Vector3f();
        ByteBuffer buf = baked.data();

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
