package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;

/** The blocks of the faces of a mesh. They are found as {@link HolePicture} finds the ones of its texels, so what is stuck to the faces has the holes that are seen in them. Zero-UI. */
final class MeshBlocks implements FaceBlocks
{
    private final CutMesh cut;
    /** The first cell of each face, and the end of the last one. */
    private final int[] starts;
    private final CutBlocks blocks;
    /** What is done to the faces when their joint takes the blocks somewhere else, or {@code null}. */
    private final BoneDeform jointed;
    /** From the space of the faces to the one of the box of the body, and back. */
    private final Matrix4f toBody = new Matrix4f();
    private final Matrix4f toFaces = new Matrix4f();
    private final CutPlaces places;
    /** The triangle of the places each one is, or {@code null} when all of them are there. */
    private final int[] triangles;
    private final GeometryKey key;

    /**
     * @param mesh      the faces
     * @param deform    what is done to them
     * @param bent      whether they are where the joint of their bone has them, and not with it straight
     * @param most      the most blocks along an edge, as their picture has it
     * @param places    where the triangles they were cut into are on them
     * @param triangles the ones that are asked about, or {@code null} for all of them
     * @return {@code null} when they lose no blocks
     */
    static MeshBlocks of(GeometryMesh mesh, BoneDeform deform, boolean bent, int most, CutPlaces places, int[] triangles)
    {
        HoleOrder order = HoleOrder.of(deform, bent);

        return order == null ? null : new MeshBlocks(mesh, HoleOrder.along(mesh, order, null, Math.min(most, mesh.mostParts())), bent || deform.body().rest() == null ? null : deform, places, triangles);
    }

    private MeshBlocks(GeometryMesh mesh, int[] along, BoneDeform jointed, CutPlaces places, int[] triangles)
    {
        CutRest rest = mesh.cut(Arrays.stream(along).map((each) -> GeometryDriver.partsOf(1, each, mesh.mostParts())).toArray(), false);

        this.cut = rest.cut();
        this.starts = this.cut.faceStarts();
        this.blocks = rest.blocks(along);
        this.jointed = jointed;
        this.places = places;
        this.triangles = triangles;
        this.key = new GeometryKey().add(mesh.placesKey()).add(Arrays.hashCode(along));

        if (jointed != null)
        {
            this.key.add(jointed.joint());
            this.toBody.set(jointed.toBody()).mul(jointed.toRoot());
            this.toFaces.set(this.toBody).invert();
        }
    }

    private MeshBlocks(MeshBlocks all, CutPlaces places, int[] triangles)
    {
        this.cut = all.cut;
        this.starts = all.starts;
        this.blocks = all.blocks;
        this.jointed = all.jointed;
        this.toBody.set(all.toBody);
        this.toFaces.set(all.toFaces);
        this.key = all.key;
        this.places = places;
        this.triangles = triangles;
    }

    /** @return the same ones for the triangles of another cut of the same faces, as in {@link #of} */
    MeshBlocks on(CutPlaces places, int[] triangles)
    {
        return new MeshBlocks(this, places, triangles);
    }

    @Override
    public GeometryBlock at(int triangle, float[] weights)
    {
        int drawn = this.triangles == null ? triangle : this.triangles[triangle];
        int face = this.places.faceOf(drawn);
        int cell = HolePicture.cellAt(this.cut, this.starts[face], this.starts[face + 1], this.places.at(drawn, 0, weights), this.places.at(drawn, 1, weights));
        GeometryBlock block = cell < 0 ? null : this.blocks.all().get(this.blocks.ofCell()[cell]);

        return block == null || this.jointed == null ? block : this.bend(block);
    }

    /** @return a block of the straight faces where the joint has it, that knows where it was */
    private GeometryBlock bend(GeometryBlock block)
    {
        GeometryBlock.Rest rest = new GeometryBlock.Rest(this.toBody.transformPosition(block.centre(), new Vector3f()), this.toBody.transformDirection(block.normal(), new Vector3f()));
        Vector3f centre = new Vector3f(rest.point());

        this.jointed.body().rest().undo(centre);

        return new GeometryBlock(block.bone(), block.piece(), block.face(), block.row(), block.column(), this.toFaces.transformPosition(centre), block.normal(), rest);
    }

    @Override
    public GeometryKey key()
    {
        return this.key;
    }
}
