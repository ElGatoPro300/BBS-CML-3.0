package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuadMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.QuadSink;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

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
    private Moved moved;

    /**
     * The buffers as they are drawn.
     *
     * @param starts the first vertex each quad of a buffer has now, and the end of the last one
     */
    public record Moved(List<BakedBuffer> buffers, List<int[]> starts)
    {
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

    /** Writes what is left of the quads of a buffer, which grows as they are cut. */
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

        /** @param last what the source was cut into, when it is cut alike now: the rest of each vertex is in it already */
        private Writer(BakedBuffer source, BakedBuffer last)
        {
            this.source = source.data();
            this.data = allocate(last.vertexCount());
            this.data.put(0, last.data(), 0, last.vertexCount() * BakedBuffer.STRIDE);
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

            this.place(at, x, y, z, normalX, normalY, normalZ);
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

        /** The same for a corner that has everything else. */
        private void move(float x, float y, float z, float normalX, float normalY, float normalZ, float[] weights)
        {
            this.place(this.count * BakedBuffer.STRIDE, x, y, z, normalX, normalY, normalZ);
            this.count += 1;
        }

        private void place(int at, float x, float y, float z, float normalX, float normalY, float normalZ)
        {
            this.data.putFloat(at, x).putFloat(at + 4, y).putFloat(at + 8, z);
            this.data.put(at + NORMAL, (byte) Math.round(normalX * NORMAL_SIZE));
            this.data.put(at + NORMAL + 1, (byte) Math.round(normalY * NORMAL_SIZE));
            this.data.put(at + NORMAL + 2, (byte) Math.round(normalZ * NORMAL_SIZE));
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

        if (run == this.last)
        {
            return this.moved;
        }

        List<BakedBuffer> moved = new ArrayList<>();
        List<int[]> starts = new ArrayList<>();
        boolean alike = this.last != null && run.isCutAs(this.last);
        int first = 0;

        for (int i = 0; i < this.buffers.size(); i++)
        {
            BakedBuffer buffer = this.buffers.get(i);
            int quads = vertices(buffer) / 4;
            int[] start = new int[quads + 1];
            Writer writer = buffer == null ? null : alike ? new Writer(buffer, this.moved.buffers().get(i)) : new Writer(buffer);
            QuadSink sink = alike && writer != null ? writer::move : writer;

            for (int quad = 0; quad < quads; quad++)
            {
                writer.quad = quad;
                run.write(first + quad, sink);
                start[quad + 1] = writer.count;
            }

            moved.add(buffer == null ? null : new BakedBuffer(writer.data, writer.count));
            starts.add(start);
            first += quads;
        }

        this.last = run;
        this.moved = new Moved(moved, starts);

        return this.moved;
    }
}
