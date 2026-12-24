package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.bend.BendDeformer;
import mchorse.bbs_mod.cubic.bend.BendMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;

import org.joml.Vector3f;

import java.util.List;

/** The geometry of a limb bent by one angle. */
public final class BentLimb extends LimbMesh
{
    private final Vector3f angle = new Vector3f();
    private ShapeKeys keys;
    private BendMesh mesh;
    private GeometryMesh faces;

    boolean matches(Vector3f angle, ShapeKeys keys)
    {
        return this.mesh != null && this.angle.equals(angle) && (keys == null ? this.keys == null : keys.equals(this.keys));
    }

    void bend(BendMesh mesh, BendDeformer deformer, Vector3f angle, ShapeKeys keys)
    {
        if (this.mesh != mesh)
        {
            this.delete();
            this.mesh = mesh;
            this.positions = new float[mesh.getVertexCount() * 3];
            this.normals = new float[mesh.getVertexCount() * 3];
            this.uvs = new float[mesh.getVertexCount() * 2];
        }

        this.angle.set(angle);
        this.keys = keys == null ? null : keys.copy();
        this.faces = null;
        this.change();

        mesh.deform(deformer, this.positions, this.normals, this.uvs);
    }

    /**
     * The same geometry for the geometry modifiers, made when one asks for it.
     *
     * @param last the one of another angle, which most of the time has the same faces, or {@code null}
     */
    GeometryMesh getFaces(String bone, GeometryMesh last, int textureWidth, int textureHeight)
    {
        if (this.faces == null)
        {
            float[] rest = this.mesh.createRest();

            this.faces = last == null ? null : last.reshape(this.positions, this.normals, this.uvs, rest);

            if (this.faces == null)
            {
                this.faces = GeometryMesh.ofTriangles(bone, this.positions, this.normals, this.uvs, this.getPieces(), rest, textureWidth, textureHeight);
            }
        }

        return this.faces;
    }

    @Override
    protected float[] getMiddles()
    {
        return this.mesh.getMiddles();
    }

    @Override
    protected List<int[]> getPieces()
    {
        return this.mesh.getPieces();
    }

    @Override
    void delete()
    {
        super.delete();

        this.mesh = null;
        this.faces = null;
        this.keys = null;
    }
}
