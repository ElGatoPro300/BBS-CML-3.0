package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.client.rendering.holes.HoleTarget;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.DeformedMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySurface;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePictures;
import mchorse.bbs_mod.modifiers.geometry.mesh.SheetHoles;

import net.minecraft.client.render.VertexConsumer;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * What the geometry modifiers do to the points of something the game writes vertex by vertex (an item, an armor). Each quad is taken back to the limb it goes
 * with, deformed there as the faces of the limb are, and written where it was going. It is read and never changed but for the quads it is given, so a draw
 * that waits in a queue keeps it. Render thread only.
 */
public final class GeometryStream
{
    /** Parts of a unit that are told apart in the matrix of what is drawn, or the camera would change it a little in each frame. */
    private static final float SNAP = 65536F;

    private final BoneDeform deform;
    private final GeometryQuads source;
    private final GeometryQuads.Run quads;
    private final Matrix4f toDraw;
    private final Matrix4f toFaces;
    private final Matrix3f normalToDraw;
    private final Matrix3f normalToFaces;
    private final List<DeformingVertexConsumer> writing = new ArrayList<>();
    private final Notes notes;
    /** Whether the draw can leave out by itself what the quads lose, and what is done to them then once somebody asks. */
    private final boolean leavesOut;
    private GeometryQuads.Apart apart;
    private boolean asked;

    /**
     * What was drawn with a stream and with the ones made of it, for what is stuck to that.
     *
     * @param drawn    by whoever draws it, as it can be drawn several times
     * @param foreseen what waits in a queue: each one says where its points go without drawing them
     */
    private record Notes(Map<Object, Consumer<GeometrySurface>> drawn, List<Runnable> foreseen)
    {}

    /**
     * @param toDraw    from the space of the faces of the limb to the one the vertices are written in
     * @param leavesOut whether the draw can leave out by itself what the quads lose ({@code Holes#canBeApart})
     * @return the stream, or {@code null} when there is no way back from there
     */
    public static GeometryStream of(GeometryQuads quads, BoneDeform deform, Matrix4f toDraw, boolean leavesOut)
    {
        return of(quads, deform, toDraw, leavesOut, new Notes(new LinkedHashMap<>(), new ArrayList<>()));
    }

    private static GeometryStream of(GeometryQuads quads, BoneDeform deform, Matrix4f toDraw, boolean leavesOut, Notes notes)
    {
        Matrix4f toFaces = new Matrix4f(toDraw).invert();

        return toFaces.isFinite() ? new GeometryStream(deform, quads, toDraw, toFaces, leavesOut, notes) : null;
    }

    private GeometryStream(BoneDeform deform, GeometryQuads quads, Matrix4f toDraw, Matrix4f toFaces, boolean leavesOut, Notes notes)
    {
        this.leavesOut = leavesOut;
        this.notes = notes;
        this.notes.drawn.put(this, this::addTo);
        this.deform = deform;
        this.source = quads;
        this.quads = quads.run(deform);
        this.toDraw = new Matrix4f(toDraw);
        this.toFaces = toFaces;
        this.normalToDraw = toDraw.normal(new Matrix3f());
        this.normalToFaces = toFaces.normal(new Matrix3f());
    }

    /** @return what the vertices have to be given to instead */
    public VertexConsumer wrap(VertexConsumer consumer)
    {
        return this.wrap(consumer, null, null);
    }

    /**
     * @param cuts   where the quads are noted before they are cut, or {@code null}
     * @param target where they can have their holes, or {@code null} when they have to be cut
     */
    public VertexConsumer wrap(VertexConsumer consumer, CutQuads cuts, HoleTarget target)
    {
        DeformingVertexConsumer deforming = new DeformingVertexConsumer(consumer, () -> this, cuts, target);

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

    /**
     * The same for something that has its faces already, in a space of its own, and does not write them one by one (a structure, a shell).
     *
     * @param matrix where it is drawn
     * @return what is done to its faces there, or {@code null} when there is no way back
     */
    public BoneDeform within(Matrix4f matrix)
    {
        Matrix4f toRoot = new Matrix4f(this.deform.toRoot()).mul(this.toFaces).mul(matrix);
        float[] values = toRoot.get(new float[16]);

        for (int i = 0; i < values.length; i++)
        {
            values[i] = Math.round(values[i] * SNAP) / SNAP;
        }

        return BoneDeform.of(this.deform.chain(), toRoot.set(values), this.deform.body());
    }

    /**
     * The same for one of the parts of what it is of, so the dissolve is stuck to the part.
     *
     * @param matrix where the part is drawn
     * @return the stream, or {@code null} when there is no way back from there
     */
    public GeometryStream at(Matrix4f matrix)
    {
        BoneDeform deform = this.within(matrix);

        return deform == null ? null : of(this.source, deform, matrix, this.leavesOut, this.notes);
    }

    /** @return what keeps the holes of something flat from one draw to the next */
    public SheetHoles.Known holes()
    {
        return this.source.holes();
    }

    /** @param drawn who draws something that is moved by itself ({@link #within}), and how it adds it to what others are stuck to */
    public void note(Object drawn, Consumer<GeometrySurface> faces)
    {
        this.notes.drawn.put(drawn, faces);
    }

    /** @param trace says where the points of a draw that waits go; it is only run when something is stuck to them */
    public void foresee(Runnable trace)
    {
        this.notes.foreseen.add(trace);
    }

    /** @return all that was drawn with it until now, and what is going to be, for what is stuck to it */
    public GeometrySurface surface()
    {
        GeometrySurface surface = new GeometrySurface();
        List<Runnable> foreseen = new ArrayList<>(this.notes.foreseen);

        this.notes.foreseen.clear();
        foreseen.forEach(Runnable::run);
        this.notes.drawn.values().forEach((each) -> each.accept(surface));

        return surface;
    }

    /** Adds all that was written until now, for what is stuck to it. */
    public void addTo(GeometrySurface surface)
    {
        DeformedMesh faces = this.quads.faces();

        if (faces != null)
        {
            surface.add(faces, this.deform.toRoot());
        }
    }

    /** The same for who leaves them out when it draws them. */
    public HolePictures pictures()
    {
        return this.source.pictures();
    }

    /** Whether the draw can leave out by itself what is lost. */
    public boolean leavesOut()
    {
        return this.leavesOut;
    }

    /** @return what is done to the quads when what they lose is left out by the draw, or {@code null} when they have to be cut */
    GeometryQuads.Apart apart()
    {
        if (!this.asked)
        {
            this.asked = true;
            this.apart = this.leavesOut ? this.quads.apart() : null;
        }

        return this.apart;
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
