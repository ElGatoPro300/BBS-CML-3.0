package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.rendering.holes.HoleTexture;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuadMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleOrder;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;
import mchorse.bbs_mod.modifiers.geometry.mesh.MeshWork;
import mchorse.bbs_mod.modifiers.geometry.mesh.QuadSink;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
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
    /**
     * How many of the dissolved ones are kept, and how many vertices they can have together. One is enough for a form and all its copies; with a smear inside of another, there is one for each two
     * copies that meet.
     */
    private static final int MOST_DISSOLVED = 64;
    private static final int MOST_VERTICES = 1000000;
    private static final int MOST_POSES = 64;

    private final List<BakedBuffer> buffers;
    private final GeometryQuadMesh mesh;
    private GeometryQuadMesh.Run last;
    /** What each run left, for as long as the run is kept. */
    private final Map<GeometryQuadMesh.Run, Moved> kept = new IdentityHashMap<>();
    /** What was dissolved, from the one used last to the one used longest ago. */
    private final List<Dissolved> dissolved = new ArrayList<>();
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
        /** Where each vertex is on the picture of its holes, for each buffer, or {@code null} when it has none. */
        private final List<int[]> spots;

        private Moved(List<BakedBuffer> buffers, List<int[]> starts, List<int[]> spots)
        {
            this.buffers = buffers;
            this.starts = starts;
            this.spots = spots;
        }

        public int[] spotsOf(int buffer)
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
     * The buffers with their holes apart: all the faces are there, and the pixels on a hole are left out when they are drawn.
     *
     * @param holes  what they have to be drawn with
     * @param buffer keeps them in the graphics card, for all the copies alike; {@code null} when something moves their points
     */
    public record Holed(Moved faces, Holes holes, StructureGpuBuffer buffer)
    {}

    /** What does not change with how much is dissolved, so one of these is for all the copies of a form. */
    private static final class Dissolved
    {
        private final GeometryKey key;
        private final HolePicture picture;
        private final HoleTexture texture;
        /** The buffers as they are. */
        private final Moved still;
        private final StructureGpuBuffer buffer;
        /** How many blocks are gone in the last poses: a see-through form asks once for each of its slices. */
        private final Map<GeometryKey, HoleAmounts> amounts = new LinkedHashMap<>(MOST_POSES, 0.75F, true)
        {
            @Override
            protected boolean removeEldestEntry(Map.Entry<GeometryKey, HoleAmounts> eldest)
            {
                return this.size() > MOST_POSES;
            }
        };
        /** Where the vertices are on the picture, for each way the quads are cut. */
        private final Map<Whole, List<int[]>> spots = new IdentityHashMap<>();

        private Dissolved(GeometryKey key, HolePicture picture, Moved still)
        {
            this.key = key;
            this.picture = picture;
            this.texture = new HoleTexture(picture);
            this.still = still;
            this.buffer = new StructureGpuBuffer(still);
        }

        private void delete()
        {
            this.texture.delete();
            this.buffer.delete();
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

        known = new Moved(moved, starts, null);

        this.kept.keySet().removeIf((each) -> !this.mesh.has(each));
        this.kept.put(run, known);

        return known;
    }

    /**
     * The same with the holes apart: the faces are only cut as much as their shape needs, and what is left out of them is told when they are drawn.
     *
     * @return {@code null} when there are no holes, or they are others in each pose
     */
    public Holed holed(GeometryStream stream, BoneDeform deform)
    {
        HoleOrder order = HoleOrder.of(deform);
        Dissolved dissolved = order == null ? null : this.dissolved(order);

        if (dissolved == null)
        {
            return null;
        }

        /* What is stuck to them needs to know which faces are there, and only then they are cut */
        stream.note(this, (surface) -> this.mesh.run(deform).addTo(surface, deform.toRoot()));

        Holes holes = new Holes(dissolved.texture, dissolved.amounts.computeIfAbsent(deform.key(), (key) -> order.amounts(dissolved.picture.box())));
        BoneDeform shape = deform.shape();

        if (shape == null || !shape.moves())
        {
            return new Holed(dissolved.still, holes, dissolved.buffer);
        }

        Moved moved = this.run(shape);
        Whole whole = this.wholeOf(this.last);

        dissolved.spots.keySet().removeIf((each) -> this.wholes.stream().noneMatch((known) -> known == each));

        return new Holed(new Moved(moved.buffers, moved.starts, dissolved.spots.computeIfAbsent(whole, (each) -> spots(each, moved, dissolved.picture))), holes, null);
    }

    private static List<int[]> spots(Whole whole, Moved moved, HolePicture picture)
    {
        List<int[]> spots = new ArrayList<>();
        int quad = 0;

        for (int i = 0; i < moved.starts.size(); i++)
        {
            int[] starts = moved.starts.get(i);
            float[] along = whole.along().get(i);
            int[] spot = new int[starts[starts.length - 1]];

            for (int each = 0; each < starts.length - 1; each++, quad++)
            {
                for (int vertex = starts[each]; vertex < starts[each + 1]; vertex++)
                {
                    spot[vertex] = picture.spot(quad, along[vertex * 2], along[vertex * 2 + 1]);
                }
            }

            spots.add(spot);
        }

        return spots;
    }

    /** @return {@code null} when there are too many quads for a picture */
    private Dissolved dissolved(HoleOrder order)
    {
        for (int i = 0; i < this.dissolved.size(); i++)
        {
            if (this.dissolved.get(i).key.equals(order.key()))
            {
                this.dissolved.add(0, this.dissolved.remove(i));

                return this.dissolved.get(0);
            }
        }

        HolePicture picture = this.mesh.picture(order);

        if (picture == null)
        {
            return null;
        }

        this.dissolved.add(0, new Dissolved(order.key(), picture, this.still(picture)));

        int most = Math.max(1, Math.min(MOST_DISSOLVED, MOST_VERTICES / Math.max(1, this.buffers.stream().mapToInt(BakedFaces::vertices).sum())));

        while (this.dissolved.size() > most)
        {
            this.dissolved.remove(most).delete();
        }

        return this.dissolved.get(0);
    }

    private Moved still(HolePicture picture)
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
                spot[vertex] = picture.spot(quad, 0F, 0F);
                spot[vertex + 1] = picture.spot(quad, 1F, 0F);
                spot[vertex + 2] = picture.spot(quad, 1F, 1F);
                spot[vertex + 3] = picture.spot(quad, 0F, 1F);
            }

            starts.add(start);
            spots.add(spot);
        }

        return new Moved(this.buffers, starts, spots);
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
