package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.cubic.round.QuadBox;

import org.joml.Matrix3f;
import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Rounds the edges of the blocks of some baked buffers. Blocks that touch have no faces where they do, so the sides there stay sharp and a wall is one piece. Where an edge ends against a block
 * that is higher or further out, that one has no face behind the edge either, and it gets a small one.
 */
public final class BakedRounding
{
    /** The faces of a block are written together. */
    private static final int WINDOW = 48;
    /** Parts of a block two corners are told apart in. */
    private static final float GRID = 1024F;
    private static final float NORMAL_SIZE = 127F;
    private static final Matrix3f BLOCKS = new Matrix3f();

    /**
     * @param buffers in the same order, {@code null} for the ones that were
     * @param starts  the first vertex each quad of a buffer has now, and the end of the last one
     */
    public record Result(List<BakedBuffer> buffers, List<int[]> starts)
    {}

    /** Where a corner of the blocks is. */
    private record Place(int x, int y, int z)
    {
        private static Place of(Vector3f point)
        {
            return new Place(Math.round(point.x * GRID), Math.round(point.y * GRID), Math.round(point.z * GRID));
        }
    }

    /** The end of an edge, told by where it is, by which way its two sides look and by how much it is rounded. */
    private record End(Place place, Place first, Place second, int radius)
    {}

    private static final class Writer
    {
        private final ByteBuffer source;
        private ByteBuffer data;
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

        /** @return where the next vertex goes */
        private int next()
        {
            if ((this.count + 1) * BakedBuffer.STRIDE > this.data.capacity())
            {
                ByteBuffer bigger = allocate(Math.max(this.count * 2, 4));

                bigger.put(0, this.data, 0, this.count * BakedBuffer.STRIDE);
                this.data = bigger;
            }

            return this.count++ * BakedBuffer.STRIDE;
        }

        private void copy(int quad)
        {
            for (int corner = 0; corner < 4; corner++)
            {
                this.data.put(this.next(), this.source, (quad * 4 + corner) * BakedBuffer.STRIDE, BakedBuffer.STRIDE);
            }
        }

        private void corner(int quad, Vector3f position, Vector3f normal, float[] weights)
        {
            int at = this.next();

            this.data.putFloat(at, position.x).putFloat(at + 4, position.y).putFloat(at + 8, position.z);

            for (int offset = 12; offset < 16; offset++)
            {
                float value = 0F;

                for (int i = 0; i < 4; i++)
                {
                    value += (this.source.get((quad * 4 + i) * BakedBuffer.STRIDE + offset) & 255) * weights[i];
                }

                this.data.put(at + offset, (byte) Math.round(value));
            }

            for (int offset = 16; offset < 24; offset += 4)
            {
                float value = 0F;

                for (int i = 0; i < 4; i++)
                {
                    value += this.source.getFloat((quad * 4 + i) * BakedBuffer.STRIDE + offset) * weights[i];
                }

                this.data.putFloat(at + offset, value);
            }

            for (int offset = 24; offset < 28; offset += 2)
            {
                float value = 0F;

                for (int i = 0; i < 4; i++)
                {
                    value += (this.source.getShort((quad * 4 + i) * BakedBuffer.STRIDE + offset) & 0xFFFF) * weights[i];
                }

                this.data.putShort(at + offset, (short) Math.round(value));
            }

            for (int axis = 0; axis < 3; axis++)
            {
                this.data.put(at + 28 + axis, (byte) Math.round(normal.get(axis) * NORMAL_SIZE));
            }
        }

        private BakedBuffer finish()
        {
            return new BakedBuffer(this.data, this.count);
        }
    }

    /** The faces of a buffer, and the box of each one. */
    private static final class Faces
    {
        private final List<Vector3f> corners = new ArrayList<>();
        private final List<Vector3f> normals = new ArrayList<>();
        private final QuadBox[] boxes;

        private Faces(BakedBuffer buffer)
        {
            for (int i = 0; i < buffer.vertexCount() / 4 * 4; i++)
            {
                int at = i * BakedBuffer.STRIDE;
                ByteBuffer data = buffer.data();

                this.corners.add(new Vector3f(data.getFloat(at), data.getFloat(at + 4), data.getFloat(at + 8)));
                this.normals.add(new Vector3f(data.get(at + 28), data.get(at + 29), data.get(at + 30)).div(NORMAL_SIZE));
            }

            this.boxes = QuadBox.find(this.corners, this.normals, WINDOW);
        }
    }

    private final float radius;
    private final int segments;
    /** The ends of the edges where a side has no face, and the ones there are twice: there the edge goes on in the next block. */
    private final Set<End> ends = new HashSet<>();
    private final Set<End> through = new HashSet<>();
    /** The faces there are. */
    private final Set<Set<Place>> drawn = new HashSet<>();

    /** @param buffers buffers of quads; the ones of something else are {@code null} */
    public static Result of(List<BakedBuffer> buffers, float radius, int segments)
    {
        return new BakedRounding(radius, segments).round(buffers);
    }

    private BakedRounding(float radius, int segments)
    {
        this.radius = radius;
        this.segments = segments;
    }

    private Result round(List<BakedBuffer> buffers)
    {
        List<Faces> all = new ArrayList<>();
        List<BakedBuffer> made = new ArrayList<>();
        List<int[]> starts = new ArrayList<>();

        for (BakedBuffer buffer : buffers)
        {
            Faces faces = buffer == null ? null : new Faces(buffer);

            all.add(faces);

            for (int quad = 0; faces != null && quad < faces.boxes.length; quad++)
            {
                this.note(faces, quad);
            }
        }

        for (int i = 0; i < buffers.size(); i++)
        {
            Faces faces = all.get(i);

            made.add(null);
            starts.add(null);

            if (faces != null)
            {
                Writer writer = new Writer(buffers.get(i));

                starts.set(i, this.write(faces, writer));
                made.set(i, writer.finish());
            }
        }

        return new Result(made, starts);
    }

    private static boolean isFirst(QuadBox[] boxes, int quad)
    {
        for (int i = Math.max(0, quad - WINDOW); i < quad; i++)
        {
            if (boxes[i] == boxes[quad])
            {
                return false;
            }
        }

        return true;
    }

    private void note(Faces faces, int quad)
    {
        Set<Place> places = new HashSet<>();

        for (int corner = 0; corner < 4; corner++)
        {
            places.add(Place.of(faces.corners.get(quad * 4 + corner)));
        }

        this.drawn.add(places);

        if (faces.boxes[quad] != null && isFirst(faces.boxes, quad))
        {
            this.eachEnd(faces.boxes[quad], (box, open, first, second, corner) ->
            {
                End end = endOf(box, first, second, corner);

                if (!this.ends.add(end))
                {
                    this.through.add(end);
                }
            });
        }
    }

    private int[] write(Faces faces, Writer writer)
    {
        int[] starts = new int[faces.boxes.length + 1];

        for (int i = 0; i < faces.boxes.length; i++)
        {
            int quad = i;
            QuadBox box = faces.boxes[quad];

            starts[quad] = writer.count;

            if (box == null || !box.round(quad, faces.normals.get(quad * 4), BLOCKS, this.radius, this.segments, (position, normal, weights) -> writer.corner(quad, position, normal, weights)))
            {
                writer.copy(quad);
            }
            else if (isFirst(faces.boxes, quad))
            {
                this.eachEnd(box, (same, open, first, second, corner) -> this.close(same, open, first, second, corner, quad, writer));
            }
        }

        starts[faces.boxes.length] = writer.count;

        return starts;
    }

    @FunctionalInterface
    private interface Ends
    {
        /**
         * @param open   the side without a face the edge ends at
         * @param first  a side of the edge
         * @param second the other one
         * @param corner the corner of the box it ends at
         */
        void accept(QuadBox box, int open, int first, int second, int corner);
    }

    /** Goes through the ends of the rounded edges of a box that are at a side without a face. */
    private void eachEnd(QuadBox box, Ends ends)
    {
        for (int open = 0; open < 6; open++)
        {
            for (int bits = 0; bits < 4 && box.isOpen(open); bits++)
            {
                int axis = open % 3;
                int one = (axis + 1) % 3;
                int other = (axis + 2) % 3;
                int first = one + (bits & 1) * 3;
                int second = other + (bits >> 1) * 3;

                if (!box.isOpen(first) && !box.isOpen(second))
                {
                    ends.accept(box, open, first, second, (open < 3 ? 0 : 1 << axis) | (bits & 1) << one | (bits >> 1) << other);
                }
            }
        }
    }

    private End endOf(QuadBox box, int first, int second, int corner)
    {
        Place a = Place.of(box.normal(first));
        Place b = Place.of(box.normal(second));
        boolean ordered = a.x() != b.x() ? a.x() < b.x() : a.y() != b.y() ? a.y() < b.y() : a.z() < b.z();

        return new End(Place.of(box.corner(corner, new Vector3f())), ordered ? a : b, ordered ? b : a, Math.round(box.room(this.radius) * GRID));
    }

    /** Puts the piece of the next block that is seen past the end of an edge, unless it has a face there or its own edge goes on. */
    private void close(QuadBox box, int open, int first, int second, int corner, int quad, Writer writer)
    {
        Set<Place> side = new HashSet<>();
        int axis = open % 3;

        for (int bits = 0; bits < 8; bits++)
        {
            if ((bits >> axis & 1) == (corner >> axis & 1))
            {
                side.add(Place.of(box.corner(bits, new Vector3f())));
            }
        }

        if (this.drawn.contains(side) || this.through.contains(endOf(box, first, second, corner)))
        {
            return;
        }

        Vector3f from = box.corner(corner, new Vector3f());
        Vector3f one = this.inside(box, corner, first % 3);
        Vector3f other = this.inside(box, corner, second % 3);
        /* It looks into the box, where the edge was taken from */
        Vector3f normal = new Vector3f(box.normal(open)).negate();
        Vector3f[] points = {from, new Vector3f(from).add(one), new Vector3f(from).add(one).add(other), new Vector3f(from).add(other)};
        boolean turned = new Vector3f(one).cross(other).dot(normal) < 0F;
        float[] weights = {0.25F, 0.25F, 0.25F, 0.25F};

        for (int i = 0; i < 4; i++)
        {
            writer.corner(quad, points[turned ? (4 - i) % 4 : i], normal, weights);
        }
    }

    /** @return the way from a corner along an edge, as far as the rounding goes */
    private Vector3f inside(QuadBox box, int corner, int axis)
    {
        Vector3f way = box.corner(corner ^ 1 << axis, new Vector3f()).sub(box.corner(corner, new Vector3f()));

        return way.normalize(box.room(this.radius));
    }
}
