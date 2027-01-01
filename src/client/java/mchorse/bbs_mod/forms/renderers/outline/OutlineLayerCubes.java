package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.rendering.VertexOffsets;
import mchorse.bbs_mod.modifiers.geometry.CutQuads;
import mchorse.bbs_mod.modifiers.outlinepercube.CubeBoxes;
import mchorse.bbs_mod.modifiers.outlinepercube.QuadCubes;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * The marks of the cubes of a layer the game draws, for an outline that goes around every cube: a mob, a block, an item or an armor comes to the mask as the
 * quads of a buffer, and its cubes are found again from them (see {@link QuadCubes}). The ones of a structure, which can have many thousands of quads and does
 * not change from frame to frame, are kept. Render thread only.
 */
final class OutlineLayerCubes
{
    /**
     * @param quads the mark of every quad, from 1 (0 for one that draws nothing)
     * @param base  the number they begin after in the view
     */
    record Marks(int[] quads, int base)
    {}

    /** @param count how many marks the quads have */
    private record Kept(int[] quads, int count)
    {}

    /** The marks of the buffers of each mesh, by their order in its draw (twice, and one more when the layers have marks of their own). */
    private final Map<Object, Map<Integer, Kept>> meshes = new WeakHashMap<>();
    private Object mesh;
    private int facing;
    private int index;

    /** See {@link ModelOutlineRenderer#withMesh}. */
    void during(Object mesh, boolean mirrored, Runnable draw)
    {
        Object previousMesh = this.mesh;
        int previousFacing = this.facing;
        int previousIndex = this.index;

        this.mesh = mesh;
        this.facing = mirrored ? -1 : 1;
        this.index = 0;

        try
        {
            draw.run();
        }
        finally
        {
            this.mesh = previousMesh;
            this.facing = previousFacing;
            this.index = previousIndex;
        }
    }

    /** A buffer has been captured by every outline that takes it: the next one is another part of the mesh. */
    void next()
    {
        this.index += 1;
    }

    /**
     * @param cuts the quads that were cut to make the ones of the buffer, or {@code null}
     * @return the marks of a buffer, or {@code null} when it has no cubes: a text, or something that is not made of quads
     */
    Marks of(OutlineCaptureGroup.Entry entry, BufferBuilder.RenderedBuffer buffer, CutQuads cuts)
    {
        BufferBuilder.DrawState parameters = buffer.drawState();
        VertexFormat format = parameters.format();
        int quads = parameters.vertexCount() / 4;

        /* What the game lights has a normal; the letters of a text have none, and are not cubes */
        if (parameters.mode() != VertexFormat.Mode.QUADS || quads == 0 || !format.getElements().contains(DefaultVertexFormat.ELEMENT_POSITION) || !format.getElements().contains(DefaultVertexFormat.ELEMENT_NORMAL))
        {
            return null;
        }

        if (cuts != null && cuts.total() == quads)
        {
            Marks whole = this.of(entry, cuts::corners, cuts.count());

            return new Marks(cuts.spread(whole.quads()), whole.base());
        }

        return this.of(entry, () -> cornersOf(buffer, format, quads), quads);
    }

    private Marks of(OutlineCaptureGroup.Entry entry, Supplier<float[]> corners, int quads)
    {
        boolean layers = entry.cubes.layers();

        if (this.mesh == null)
        {
            QuadCubes cubes = new QuadCubes(corners.get(), quads, this.facing);

            return new Marks(number(cubes, entry.boxes, layers, () -> entry.view.reserveCubes(1) + 1), 0);
        }

        Map<Integer, Kept> buffers = this.meshes.computeIfAbsent(this.mesh, (key) -> new HashMap<>());
        int key = this.index * 2 + (layers ? 1 : 0);
        Kept kept = buffers.get(key);

        if (kept == null || kept.quads().length != quads)
        {
            int[] count = {0};
            int[] marks = number(new QuadCubes(corners.get(), quads, this.facing), new CubeBoxes(), layers, () -> ++count[0]);

            kept = new Kept(marks, count[0]);
            buffers.put(key, kept);
        }

        return new Marks(kept.quads(), entry.view.reserveCubes(kept.count()));
    }

    /** @return the mark of every quad */
    private static int[] number(QuadCubes cubes, CubeBoxes known, boolean layers, IntSupplier next)
    {
        List<QuadCubes.Box> boxes = cubes.boxes();
        int[] marks = new int[boxes.size()];
        int[] quads = cubes.cubes();

        for (int i = 0; i < marks.length; i++)
        {
            marks[i] = known.mark(boxes.get(i), layers, next);
        }

        for (int i = 0; i < quads.length; i++)
        {
            quads[i] = quads[i] < 0 ? 0 : marks[quads[i]];
        }

        return quads;
    }

    private static float[] cornersOf(BufferBuilder.RenderedBuffer buffer, VertexFormat format, int quads)
    {
        ByteBuffer data = buffer.vertexBuffer();
        int stride = format.getVertexSize();
        int at = data.position() + VertexOffsets.of(format, DefaultVertexFormat.ELEMENT_POSITION);
        float[] corners = new float[quads * QuadCubes.QUAD];

        for (int i = 0; i < corners.length; i += 3, at += stride)
        {
            corners[i] = data.getFloat(at);
            corners[i + 1] = data.getFloat(at + 4);
            corners[i + 2] = data.getFloat(at + 8);
        }

        return corners;
    }
}
