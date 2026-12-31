package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineRecordedMesh;
import mchorse.bbs_mod.modifiers.geometry.CutQuads;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.rendering.soft.SoftRange;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * BakedStructure
 *
 * Pre-tesselated structure mesh holding vertex buffers partitioned by RenderType, as {@link StructureBaker} leaves them.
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

    private static int globalGeneration;

    private final List<BakedLayer> layers;
    private final List<BlockGroup> groups;
    private final Set<TextureAtlasSprite> sprites;
    private final StructureRenderWorld world;
    private final int generation;
    private BakedFaces faces;
    /** What is drawn instead of the layers while the geometry modifiers move their points, or {@code null}. */
    private BakedFaces.Moved moved;
    /** What is left out of them when they are drawn, or {@code null}. */
    private Holes holes;

    BakedStructure(StructureRenderWorld world, List<BakedLayer> layers, List<BlockGroup> groups, Set<TextureAtlasSprite> sprites)
    {
        this.world = world;
        this.layers = layers;
        this.groups = groups;
        this.sprites = sprites;
        this.generation = globalGeneration;
    }

    /**
     * @param radius   how far from the edges of its blocks they start to be rounded, in blocks
     * @param segments faces from each side of an edge to its middle
     * @return the same blocks with their edges rounded
     */
    public BakedStructure rounded(float radius, int segments)
    {
        BakedRounding.Result made = BakedRounding.of(
            this.layers.stream().map((baked) -> baked.drawMode() == PrimitiveTopology.QUADS ? new BakedBuffer(baked.data(), baked.vertexCount()) : null).toList(), radius, segments
        );
        List<BakedLayer> layers = new ArrayList<>();
        List<BlockGroup> groups = new ArrayList<>();

        for (int i = 0; i < this.layers.size(); i++)
        {
            BakedBuffer buffer = made.buffers().get(i);

            layers.add(buffer == null ? this.layers.get(i) : new BakedLayer(this.layers.get(i).layer(), buffer.data(), buffer.vertexCount()));
        }

        for (BlockGroup group : this.groups)
        {
            int[] starts = made.starts().get(group.layer());
            int first = starts == null ? group.first() : starts[group.first() / 4];
            int end = starts == null ? first + group.count() : starts[(group.first() + group.count()) / 4];

            groups.add(new BlockGroup(group.layer(), first, end - first, group.translucent(), group.x(), group.y(), group.z()));
        }

        return new BakedStructure(this.world, layers, groups, this.sprites);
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
        return !this.layers.isEmpty() && this.layers.stream().allMatch((baked) -> baked.drawMode() == PrimitiveTopology.QUADS);
    }

    /**
     * @param eye from the structure to the eye
     * @return the blocks from the farthest to the nearest: the first vertex of each one and how many it has, with the layers one after another
     */
    int[] backToFront(Matrix4f eye, SoftRange range)
    {
        int[] starts = new int[this.layers.size()];

        for (int i = 1; i < starts.length; i++)
        {
            starts[i] = starts[i - 1] + this.layers.get(i - 1).vertexCount();
        }

        List<BlockGroup> ordered = BlockGroup.backToFront(this.groups, eye, range);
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
            if (baked.drawMode() == PrimitiveTopology.QUADS)
            {
                quads += baked.vertexCount() / 4;
            }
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
            if (baked.drawMode() != PrimitiveTopology.QUADS)
            {
                continue;
            }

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

    /**
     * The layer a block layer is drawn with. The baked colors carry no shade of the faces (see {@link StructureLighting}): the layers of the entities shade them by their normal, and the ones of the
     * terrain do not.
     */
    public static RenderType getEntityLayer(boolean translucent)
    {
        return translucent ? Sheets.translucentItemSheet() : Sheets.cutoutBlockItemSheet();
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

    /** Draws one that is not see-through with its holes apart, from the graphics card. @return whether it did: something may need its vertices, or move them */
    public boolean drawHoled(PoseStack stack, CustomVertexConsumerProvider consumers, int contextLight, Color shade)
    {
        BakedFaces.Holed holed = this.holed(stack.last(), consumers);

        if (holed == null || holed.buffer() == null)
        {
            return false;
        }

        boolean[] drawn = {false};

        this.with(holed, consumers, () -> drawn[0] = StructureGpuBuffer.canBeUsed() && holed.buffer().draw(this, stack, contextLight, shade, holed.holes()));
        holed.holes().finish();

        return drawn[0];
    }

    private BakedFaces faces()
    {
        if (this.faces == null)
        {
            this.faces = new BakedFaces(this.layers.stream().map((baked) -> baked.drawMode() == PrimitiveTopology.QUADS ? new BakedBuffer(baked.data(), baked.vertexCount()) : null).toList());
        }

        return this.faces;
    }

    /**
     * The structure with its points where the geometry modifiers leave them, and the holes of a dissolve apart.
     *
     * @return {@code null} when nothing is done to it
     */
    BakedFaces.Holed holed(PoseStack.Pose entry, CustomVertexConsumerProvider consumers)
    {
        GeometryStream stream = consumers.getStream();
        BoneDeform deform = stream == null ? null : stream.within(entry.pose());

        if (deform == null)
        {
            return null;
        }

        BakedFaces.Holed holed = this.faces().drawn(stream, deform, !consumers.isTracing() && Holes.areSupportedByBlocks());

        return this.isMadeOfQuads() ? holed : new BakedFaces.Holed(holed.faces(), holed.holes(), null);
    }

    /** Runs a draw of the structure with its holes apart. The layers that are written get them by themselves. */
    void with(BakedFaces.Holed holed, CustomVertexConsumerProvider consumers, Runnable draw)
    {
        BakedFaces.Moved previous = this.moved;
        Holes previousHoles = this.holes;

        this.moved = holed.faces();
        this.holes = holed.holes();

        try
        {
            consumers.holed(holed.holes(), draw);
        }
        finally
        {
            this.moved = previous;
            this.holes = previousHoles;
        }
    }

    /** Runs a draw of the structure with its points where the geometry modifiers leave them. All of them are moved at once here, and not one face after another by the provider. */
    private void moving(PoseStack.Pose entry, CustomVertexConsumerProvider consumers, Runnable draw)
    {
        BakedFaces.Holed holed = this.holed(entry, consumers);

        if (holed == null)
        {
            consumers.deforming(null, draw);
        }
        else
        {
            this.with(holed, consumers, draw);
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
            RenderType[] targets = new RenderType[layerConsumers.length];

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
                    targets[li] = CustomVertexConsumerProvider.lastLayer();
                }

                this.replay(out, targets[li], li, pose, normalMatrix, contextBlock, contextSky, tint, picking, skyOccluded, group.first(), group.count());
            }

            return;
        }

        for (int i = 0; i < this.layers.size(); i++)
        {
            BakedLayer baked = this.layers.get(i);

            VertexConsumer out = consumers.getBuffer(getEntityLayer(baked.isTranslucent()));

            this.replay(out, CustomVertexConsumerProvider.lastLayer(), i, pose, normalMatrix, contextBlock, contextSky, tint, picking, skyOccluded, 0, baked.vertexCount());
        }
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
        this.renderSoft(entry, consumers, contextLight, tint, view, stamp, StructureFilter.NONE, SoftRange.ALL);
    }

    public void renderSoft(
        PoseStack.Pose entry, CustomVertexConsumerProvider consumers, int contextLight, int tint, Matrix4f view, boolean stamp, StructureFilter filter, SoftRange range
    )
    {
        if (consumers.getStream() != null)
        {
            this.moving(entry, consumers, () -> this.renderSoft(entry, consumers, contextLight, tint, view, stamp, filter, range));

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
            ordered = BlockGroup.backToFront(ordered, new Matrix4f(view).mul(pose), range);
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

            this.replay(out, CustomVertexConsumerProvider.lastLayer(), group.layer(), pose, normalMatrix, contextBlock, contextSky, tint, false, skyOccluded, group.first(), group.count());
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
            this.replay(out, CustomVertexConsumerProvider.lastLayer(), i, pose, normalMatrix, contextBlock, contextSky, tint, false, skyOccluded, 0, this.layers.get(i).vertexCount());
        }
    }

    /** Where a vertex would be drawn if nothing moved it. */
    private Vector3f corner(int layer, int vertex, Matrix4f pose)
    {
        ByteBuffer data = this.layers.get(layer).data();
        int at = vertex * BakedBuffer.STRIDE;

        return pose.transformPosition(new Vector3f(data.getFloat(at), data.getFloat(at + 4), data.getFloat(at + 8)));
    }

    /**
     * Draws some whole quads of a layer.
     *
     * @param target the layer the provider gave the consumer for
     */
    private void replay(VertexConsumer out, RenderType target, int layer, Matrix4f pose, Matrix3f normalMatrix, int contextBlock, int contextSky, int tint, boolean picking, boolean skyOccluded, int first, int count)
    {
        BakedBuffer now = this.moved == null ? null : this.moved.buffers().get(layer);
        int start = now == null ? first : this.moved.startOf(layer, first);
        int end = now == null ? first + count : this.moved.startOf(layer, first + count);
        CutQuads cuts = now == null ? null : CutQuads.of(target);

        for (int quad = first; cuts != null && quad < first + count; quad += 4)
        {
            cuts.quad(this.corner(layer, quad, pose), this.corner(layer, quad + 1, pose), this.corner(layer, quad + 2, pose), this.corner(layer, quad + 3, pose));
            cuts.pieces((this.moved.startOf(layer, quad + 4) - this.moved.startOf(layer, quad)) / 4);
        }

        if (this.holes != null && now != null && end > start)
        {
            HoleBatch.hold(target, this.holes);
        }

        BakedVertices.write(out, now == null ? this.layers.get(layer).data() : now.data(), pose, normalMatrix, contextBlock, contextSky, tint, picking, skyOccluded, now == null ? null : this.moved.spotsOf(layer), start, end - start);
    }
}
