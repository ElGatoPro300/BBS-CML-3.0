package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.DeformedMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryDriver;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;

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
    private final List<int[]> pieces = new ArrayList<>();

    boolean matches(GeometryMesh source, GeometryKey key)
    {
        return this.source == source && this.key.equals(key);
    }

    boolean isLasting()
    {
        return this.lasting;
    }

    void deform(GeometryMesh source, GeometryKey key, BoneDeform deform)
    {
        this.source = source;
        this.key = key;
        this.lasting = deform.isStill();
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
