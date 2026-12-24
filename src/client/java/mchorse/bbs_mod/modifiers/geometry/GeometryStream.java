package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;

import net.minecraft.client.render.VertexConsumer;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * What the geometry modifiers do to the points of something the game writes vertex by vertex (an item, an armor). Each quad is taken back to the limb it goes
 * with, deformed there as the faces of the limb are, and written where it was going. It is read and never changed but for the quads it is given, so a draw
 * that waits in a queue keeps it. Render thread only.
 */
public final class GeometryStream
{
    private final GeometryQuads.Run quads;
    private final Matrix4f toDraw;
    private final Matrix4f toFaces;
    private final Matrix3f normalToDraw;
    private final Matrix3f normalToFaces;
    private final List<DeformingVertexConsumer> writing = new ArrayList<>();

    /**
     * @param toDraw from the space of the faces of the limb to the one the vertices are written in
     * @return the stream, or {@code null} when there is no way back from there
     */
    public static GeometryStream of(GeometryQuads quads, BoneDeform deform, Matrix4f toDraw)
    {
        Matrix4f toFaces = new Matrix4f(toDraw).invert();

        return toFaces.isFinite() ? new GeometryStream(quads.run(deform), toDraw, toFaces) : null;
    }

    private GeometryStream(GeometryQuads.Run quads, Matrix4f toDraw, Matrix4f toFaces)
    {
        this.quads = quads;
        this.toDraw = new Matrix4f(toDraw);
        this.toFaces = toFaces;
        this.normalToDraw = toDraw.normal(new Matrix3f());
        this.normalToFaces = toFaces.normal(new Matrix3f());
    }

    /** @return what the vertices have to be given to instead */
    public VertexConsumer wrap(VertexConsumer consumer)
    {
        DeformingVertexConsumer deforming = new DeformingVertexConsumer(consumer, this);

        this.writing.add(deforming);

        return deforming;
    }

    /** Writes the quads that are whole and still wait: without a normal nothing says that a vertex ended. */
    public void flush()
    {
        for (DeformingVertexConsumer consumer : this.writing)
        {
            consumer.flush();
        }
    }

    /** The buffers it was writing in are not open any more. */
    public void close()
    {
        this.flush();
        this.writing.clear();
    }

    /**
     * @param matrix where something is drawn
     * @param point  a point of it
     * @return where it seems to be once it is deformed, as one thing, for who only needs to know that (the order of the translucent draws)
     */
    public Matrix4f follow(Matrix4f matrix, Vector3f point)
    {
        Vector3f there = this.toFaces.transformPosition(matrix.transformPosition(point, new Vector3f()));

        return new Matrix4f(this.toDraw).mul(this.quads.near(there)).mul(this.toFaces).mul(matrix);
    }

    GeometryQuads.Run quads()
    {
        return this.quads;
    }

    void toFaces(Vector3f position, Vector3f normal)
    {
        this.toFaces.transformPosition(position);
        this.normalToFaces.transform(normal).normalize();

        /* A layer without normals */
        if (!normal.isFinite())
        {
            normal.zero();
        }
    }

    void toDraw(Vector3f position, Vector3f normal)
    {
        this.toDraw.transformPosition(position);
        this.normalToDraw.transform(normal).normalize();

        if (!normal.isFinite())
        {
            normal.zero();
        }
    }
}
