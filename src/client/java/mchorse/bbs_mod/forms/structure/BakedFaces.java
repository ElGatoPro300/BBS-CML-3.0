package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuadMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.MeshWork;
import mchorse.bbs_mod.modifiers.geometry.mesh.QuadSink;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The faces of some baked buffers, for the geometry modifiers to move their points. It gives buffers of the same kind, so whoever draws them does not have to
 * know. It is made the first time something moves them, as finding the faces of a big structure takes a while. Render thread only.
 */
public final class BakedFaces
{
    /** Where each thing is in a vertex, after its place. */
    private static final int COLOR = 12;
    private static final int TEXTURE = 16;
    private static final int LIGHT = 24;
    private static final int NORMAL = 28;
    private static final float NORMAL_SIZE = 127F;

    private final List<BakedBuffer> buffers;
    private final GeometryQuadMesh mesh;
    private GeometryQuadMesh.Run last;
    /** What each run left, for as long as the run is kept. */
    private final Map<GeometryQuadMesh.Run, Moved> kept = new IdentityHashMap<>();
    /** For each run that only leaves out blocks, the buffers as they are with its holes on a mask, the same. */
    private final Map<GeometryQuadMesh.Run, Moved> masks = new IdentityHashMap<>();
    /** From the one used last to the one used longest ago. */
    private final List<Whole> wholes = new ArrayList<>();

    /**
     * The buffers as they are drawn.
     *
     * @param starts the first vertex each quad of a buffer has now, and the end of the last one
     */
    public static final class Moved
    {
        private final List<BakedBuffer> buffers;
        private final List<int[]> starts;
        /** The structure as if it was baked like this, once somebody asks for it ({@link BakedStructure#cut}). */
        BakedStructure.Cut cut;
        /** Where each vertex is on the mask of its holes, for each buffer, or {@code null} when they have none. */
        private final List<int[]> spots;
        private final HoleMask mask;

        private Moved(List<BakedBuffer> buffers, List<int[]> starts)
        {
            this(buffers, starts, null, null);
        }

        private Moved(List<BakedBuffer> buffers, List<int[]> starts, List<int[]> spots, HoleMask mask)
        {
            this.buffers = buffers;
            this.starts = starts;
            this.spots = spots;
            this.mask = mask;
        }

        /** @return the holes to draw it with, which are not left out of the buffers, or {@code null} */
        HoleMask mask()
        {
            return this.mask;
        }

        int[] spotsOf(int buffer)
        {
            return this.spots == null ? null : this.spots.get(buffer);
        }

        public List<BakedBuffer> buffers()
        {
            return this.buffers;
        }

        /** @return the first vertex of what was the quad of a vertex */
        int startOf(int buffer, int vertex)
        {
            return this.starts.get(buffer)[vertex / 4];
        }

        /** @return the middle of what is left of some vertices of a buffer, or {@code null} when nothing is */
        Vector3f middle(int buffer, int first, int count)
        {
            int start = this.startOf(buffer, first);
            int end = this.startOf(buffer, first + count);
            ByteBuffer data = this.buffers.get(buffer).data();
            Vector3f middle = new Vector3f();

            for (int i = start; i < end; i++)
            {
                int at = i * BakedBuffer.STRIDE;

                middle.add(data.getFloat(at), data.getFloat(at + 4), data.getFloat(at + 8));
            }

            return end > start ? middle.div(end - start) : null;
        }
    }

    /**
     * The buffers with all their cells where they are at rest. Only that changes from one pose to another, and which ones are left out, so a pose copies them.
     *
     * @param cut   what the quads are cut into
     * @param first the first vertex of each cell in its buffer, and after them the end of the last one; two cells have the same when the first of them has no area
     * @param places  where the place of each vertex is among the ones of a run
     * @param normals where its normal is
     * @param along   where each vertex is on its quad, from the first corner to the second one and from that to the third: two numbers from 0 to 1
     */
    private record Whole(Object cut, List<BakedBuffer> buffers, List<int[]> first, List<int[]> places, List<int[]> normals, List<float[]> along)
    {}

    /** Writes the cells of the quads of a buffer, which grows as they are cut. */
    private static final class Writer implements QuadSink
    {
        private final ByteBuffer source;
        private ByteBuffer data;
        private int quad;
        private int count;

        private Writer(BakedBuffer source)
        {
            this.source = source.data();
            this.data = allocate(source.vertexCount());
        }

        private static ByteBuffer allocate(int vertices)
        {
            return ByteBuffer.allocate(vertices * BakedBuffer.STRIDE).order(ByteOrder.nativeOrder());
        }

        @Override
        public void corner(float x, float y, float z, float normalX, float normalY, float normalZ, float[] weights)
        {
            if ((this.count + 1) * BakedBuffer.STRIDE > this.data.capacity())
            {
                ByteBuffer bigger = allocate(Math.max(this.count * 2, 4));

                bigger.put(0, this.data, 0, this.count * BakedBuffer.STRIDE);
                this.data = bigger;
            }

            int at = this.count * BakedBuffer.STRIDE;

            this.data.putFloat(at, x).putFloat(at + 4, y).putFloat(at + 8, z);
            this.data.put(at + NORMAL, (byte) Math.round(normalX * NORMAL_SIZE));
            this.data.put(at + NORMAL + 1, (byte) Math.round(normalY * NORMAL_SIZE));
            this.data.put(at + NORMAL + 2, (byte) Math.round(normalZ * NORMAL_SIZE));
            this.count += 1;

            for (int offset = COLOR; offset < COLOR + 4; offset++)
            {
                float value = 0F;

                for (int i = 0; i < 4; i++)
                {
                    value += (this.source.get(this.vertex(i) + offset) & 255) * weights[i];
                }

                this.data.put(at + offset, (byte) Math.round(value));
            }

            for (int offset = TEXTURE; offset < LIGHT; offset += 4)
            {
                float value = 0F;

                for (int i = 0; i < 4; i++)
                {
                    value += this.source.getFloat(this.vertex(i) + offset) * weights[i];
                }

                this.data.putFloat(at + offset, value);
            }

            for (int offset = LIGHT; offset < NORMAL; offset += 2)
            {
                float value = 0F;

                for (int i = 0; i < 4; i++)
                {
                    value += (this.source.getShort(this.vertex(i) + offset) & 0xFFFF) * weights[i];
                }

                this.data.putShort(at + offset, (short) Math.round(value));
            }
        }


        /** Where a corner of the quad that is being written is in the source. */
        private int vertex(int corner)
        {
            return (this.quad * 4 + corner) * BakedBuffer.STRIDE;
        }
    }

    /** @param buffers buffers of quads; the ones of something else are {@code null} */
    public BakedFaces(List<BakedBuffer> buffers)
    {
        int vertices = buffers.stream().mapToInt(BakedFaces::vertices).sum();
        float[] positions = new float[vertices * 3];
        float[] normals = new float[vertices * 3];
        float[] uvs = new float[vertices * 2];
        int to = 0;

        for (BakedBuffer buffer : buffers)
        {
            for (int i = 0; i < vertices(buffer); i++)
            {
                int at = i * BakedBuffer.STRIDE;

                for (int axis = 0; axis < 3; axis++)
                {
                    positions[to * 3 + axis] = buffer.data().getFloat(at + axis * 4);
                    normals[to * 3 + axis] = buffer.data().get(at + NORMAL + axis) / NORMAL_SIZE;
                }

                uvs[to * 2] = buffer.data().getFloat(at + TEXTURE);
                uvs[to * 2 + 1] = buffer.data().getFloat(at + TEXTURE + 4);
                to += 1;
            }
        }

        this.buffers = buffers;
        this.mesh = new GeometryQuadMesh(PieceReach.FORM, positions, normals, uvs);
    }

    private static int vertices(BakedBuffer buffer)
    {
        return buffer == null ? 0 : buffer.vertexCount() / 4 * 4;
    }

    /** Says to what is drawn what was done to the faces the last time, for what is stuck to them. */
    public void note(GeometryStream stream, BoneDeform deform)
    {
        GeometryQuadMesh.Run run = this.last;

        stream.note(this, (surface) -> run.addTo(surface, deform.toRoot()));
    }

    /** @return the buffers as a deform leaves them; the last ones are kept, for the other passes of the draw */
    public Moved run(BoneDeform deform)
    {
        GeometryQuadMesh.Run run = this.mesh.run(deform);

        this.last = run;

        Moved known = this.kept.get(run);

        if (known != null)
        {
            return known;
        }

        Whole whole = this.wholeOf(run);
        List<BakedBuffer> moved = new ArrayList<>();
        List<int[]> starts = new ArrayList<>();
        int quad = 0;

        for (int i = 0; i < this.buffers.size(); i++)
        {
            int[] start = new int[vertices(this.buffers.get(i)) / 4 + 1];

            moved.add(this.buffers.get(i) == null ? null : write(whole, run, i, quad, start));
            starts.add(start);
            quad += start.length - 1;
        }

        known = new Moved(moved, starts);

        this.kept.keySet().removeIf((each) -> !this.mesh.has(each));
        this.kept.put(run, known);

        return known;
    }

    /**
     * The same with the holes apart: the faces are only cut as much as their shape needs, and what is left out of them is on a mask.
     *
     * @return {@code null} when there are no holes, or they are not the same ones in every pose
     */
    Moved masked(GeometryStream stream, BoneDeform deform)
    {
        BoneDeform holes = deform.holes();
        GeometryQuadMesh.Run left = holes == null ? null : this.mesh.run(holes);

        if (left == null || left.holes() == null)
        {
            return null;
        }

        /* What is stuck to them needs to know which faces are there, and only then they are cut */
        stream.note(this, (surface) -> this.mesh.run(deform).addTo(surface, deform.toRoot()));

        Moved still = this.stillOf(left);
        BoneDeform shape = deform.shape();

        if (shape == null || !shape.moves())
        {
            return still;
        }

        Moved moved = this.run(shape);
        Whole whole = this.wholeOf(this.last);
        List<int[]> spots = new ArrayList<>();
        int quad = 0;

        for (int i = 0; i < this.buffers.size(); i++)
        {
            int[] starts = moved.starts.get(i);
            int[] spot = new int[starts[starts.length - 1]];

            for (int each = 0; each < starts.length - 1; each++, quad++)
            {
                for (int vertex = starts[each]; vertex < starts[each + 1]; vertex++)
                {
                    spot[vertex] = left.holes().spot(quad, whole.along().get(i)[vertex * 2], whole.along().get(i)[vertex * 2 + 1]);
                }
            }

            spots.add(spot);
        }

        return new Moved(moved.buffers, moved.starts, spots, still.mask);
    }

    /** @return the buffers as they are, with the holes of a run */
    private Moved stillOf(GeometryQuadMesh.Run holes)
    {
        this.masks.entrySet().removeIf((entry) ->
        {
            boolean gone = !this.mesh.has(entry.getKey());

            if (gone)
            {
                entry.getValue().mask.delete();
            }

            return gone;
        });

        return this.masks.computeIfAbsent(holes, this::still);
    }

    private Moved still(GeometryQuadMesh.Run holes)
    {
        List<int[]> starts = new ArrayList<>();
        List<int[]> spots = new ArrayList<>();
        int quad = 0;

        for (BakedBuffer buffer : this.buffers)
        {
            int[] start = new int[vertices(buffer) / 4 + 1];
            int[] spot = new int[vertices(buffer)];

            for (int each = 0; each < start.length - 1; each++, quad++)
            {
                int vertex = each * 4;

                start[each + 1] = vertex + 4;
                spot[vertex] = holes.holes().spot(quad, 0F, 0F);
                spot[vertex + 1] = holes.holes().spot(quad, 1F, 0F);
                spot[vertex + 2] = holes.holes().spot(quad, 1F, 1F);
                spot[vertex + 3] = holes.holes().spot(quad, 0F, 1F);
            }

            starts.add(start);
            spots.add(spot);
        }

        return new Moved(this.buffers, starts, spots, new HoleMask(holes.holes()));
    }

    private Whole wholeOf(GeometryQuadMesh.Run run)
    {
        Whole known = null;

        for (int i = 0; i < this.wholes.size() && known == null; i++)
        {
            known = this.wholes.get(i).cut() == run.cut() ? this.wholes.remove(i) : null;
        }

        this.wholes.add(0, known == null ? this.whole(run) : known);

        if (this.wholes.size() > GeometryQuadMesh.MAX_CUTS)
        {
            this.wholes.remove(GeometryQuadMesh.MAX_CUTS);
        }

        return this.wholes.get(0);
    }

    private Whole whole(GeometryQuadMesh.Run run)
    {
        List<BakedBuffer> whole = new ArrayList<>();
        List<int[]> first = new ArrayList<>();
        List<int[]> places = new ArrayList<>();
        List<int[]> normals = new ArrayList<>();
        List<float[]> alongs = new ArrayList<>();
        int before = 0;

        for (BakedBuffer buffer : this.buffers)
        {
            int quads = vertices(buffer) / 4;
            int cells = run.cell(before);
            int[] at = new int[run.cell(before + quads) - cells + 1];
            Writer writer = buffer == null ? null : new Writer(buffer);
            int[] place = new int[(at.length - 1) * 4];
            int[] normal = new int[place.length];
            float[] along = new float[place.length * 2];
            QuadSink sink = (x, y, z, normalX, normalY, normalZ, weights) ->
            {
                along[writer.count * 2] = weights[1] + weights[2];
                along[writer.count * 2 + 1] = weights[2] + weights[3];
                writer.corner(x, y, z, normalX, normalY, normalZ, weights);
            };

            for (int quad = 0; quad < quads; quad++)
            {
                writer.quad = quad;

                for (int cell = run.cell(before + quad); cell < run.cell(before + quad + 1); cell++)
                {
                    run.writeRest(cell, sink, place, normal, writer.count);
                    at[cell - cells + 1] = writer.count;
                }
            }

            whole.add(buffer == null ? null : new BakedBuffer(writer.data, writer.count));
            first.add(at);
            places.add(place);
            normals.add(normal);
            alongs.add(along);
            before += quads;
        }

        return new Whole(run.cut(), whole, first, places, normals, alongs);
    }

    /** Writes where a corner is, in a vertex that has everything else. */
    private static void place(ByteBuffer data, int at, float[] positions, int place, float[] normals, int normal)
    {
        data.putFloat(at, positions[place]).putFloat(at + 4, positions[place + 1]).putFloat(at + 8, positions[place + 2]);

        for (int axis = 0; axis < 3; axis++)
        {
            float value = normals[normal + axis] * NORMAL_SIZE;

            /* The nearest whole number, both ways */
            data.put(at + NORMAL + axis, (byte) (value + (value < 0F ? -0.5F : 0.5F)));
        }
    }

    /**
     * @param before the first quad of the buffer among the ones of all of them
     * @param start  gets the first vertex of each quad, and the end of the last one
     */
    private static BakedBuffer write(Whole cells, GeometryQuadMesh.Run run, int index, int before, int[] start)
    {
        BakedBuffer whole = cells.buffers().get(index);
        int[] first = cells.first().get(index);
        int zero = run.cell(before);
        int[] places = cells.places().get(index);
        int[] normals = cells.normals().get(index);
        int[] at = new int[first.length];
        boolean moves = run.moves();

        for (int i = 0; i < first.length - 1; i++)
        {
            at[i + 1] = at[i] + (run.isKept(zero + i) ? first[i + 1] - first[i] : 0);
        }

        for (int quad = 0; quad < start.length; quad++)
        {
            start[quad] = at[run.cell(before + quad) - zero];
        }

        int count = at[first.length - 1];
        ByteBuffer data = Writer.allocate(count);

        MeshWork.run(first.length - 1, (from, end) ->
        {
            for (int cell = from; cell < end; cell++)
            {
                int initial = cell;

                /* The ones that follow each other are copied at once */
                while (cell < end && run.isKept(zero + cell))
                {
                    cell += 1;
                }

                int length = at[cell] - at[initial];

                data.put(at[initial] * BakedBuffer.STRIDE, whole.data(), first[initial] * BakedBuffer.STRIDE, length * BakedBuffer.STRIDE);

                for (int i = 0; moves && i < length; i++)
                {
                    place(data, (at[initial] + i) * BakedBuffer.STRIDE, run.positions(), places[first[initial] + i], run.normals(), normals[first[initial] + i]);
                }
            }
        });

        return new BakedBuffer(data, count);
    }
}
