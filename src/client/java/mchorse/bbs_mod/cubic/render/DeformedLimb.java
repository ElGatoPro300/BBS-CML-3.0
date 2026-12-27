package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.client.rendering.holes.HoleTexture;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.DeformedMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryDriver;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;

import java.util.ArrayList;
import java.util.List;

/** The geometry of a limb as the geometry modifiers leave it in one pose. */
final class DeformedLimb extends LimbMesh
{
    /** What it was made of. The faces are the ones of an angle of the joint and of some shape keys, so they say both. */
    private GeometryMesh source;
    private GeometryKey key;
    /** Whether it serves for every pose. */
    private boolean lasting;
    private DeformedMesh mesh;
    /** The ones of the draw that asked for it last, as all the copies of a form share it. */
    private Holes holes;
    private int[] spots;
    private final List<int[]> pieces = new ArrayList<>();

    boolean matches(GeometryMesh source, GeometryKey key)
    {
        return this.source == source && this.key.equals(key);
    }

    boolean isLasting()
    {
        return this.lasting;
    }

    /**
     * @param texture the picture of the holes of its faces, or {@code null} when they are not told apart
     * @param amounts how many of them there are
     */
    void hole(HoleTexture texture, HoleAmounts amounts)
    {
        this.holes = texture == null ? null : new Holes(texture, amounts);
        this.spots = texture == null ? null : this.mesh.spots().apply(texture.picture());
    }

    @Override
    protected Holes getHoles()
    {
        return this.holes;
    }

    @Override
    protected int[] getSpots()
    {
        return this.spots;
    }

    /** @param deform what is done to the faces, or {@code null} for nothing: they are drawn as they are, without the ones nobody can see */
    void deform(GeometryMesh source, GeometryKey key, BoneDeform deform)
    {
        this.source = source;
        this.key = key;
        this.lasting = deform == null || deform.isStill();
        this.mesh = GeometryDriver.run(source, deform);
        this.positions = this.mesh.positions();
        this.normals = this.mesh.normals();
        this.pieces.clear();

        for (int i = 0; i < this.mesh.first().length; i++)
        {
            this.pieces.add(new int[] {this.mesh.first()[i], this.mesh.count()[i]});
        }

        /* A limb that is cut alike has the very same ones */
        this.change(this.uvs != this.mesh.uvs());
        this.uvs = this.mesh.uvs();
    }

    @Override
    public DeformedMesh getDeformed()
    {
        return this.mesh;
    }

    @Override
    protected float[] getMiddles()
    {
        return this.mesh.middles();
    }

    @Override
    protected List<int[]> getPieces()
    {
        return this.pieces;
    }

    @Override
    void delete()
    {
        super.delete();

        this.source = null;
        this.key = null;
    }
}
