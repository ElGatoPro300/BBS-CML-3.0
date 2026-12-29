package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.bend.BendDeformer;
import mchorse.bbs_mod.cubic.bend.BendMesh;
import mchorse.bbs_mod.cubic.data.model.LimbSkin;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The geometry of a limb bent by one angle. */
public final class BentLimb extends LimbMesh
{
    private final Vector3f angle = new Vector3f();
    private ShapeKeys keys;
    private BendMesh mesh;
    /** For the geometry modifiers, by what the limb is drawn with. */
    private final Map<LimbSkin, GeometryMesh> faces = new HashMap<>();

    /** @return from the space the faces are at rest in ({@link BendMesh#createRest}) to the one of the vertices of the model */
    static Matrix4f fromRest(ModelGroup limb)
    {
        return new Matrix4f().translate(new Vector3f(limb.initial.pivot).div(16F)).rotate(limb.joint.frame);
    }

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
        this.faces.clear();
        this.change();

        mesh.deform(deformer, this.positions, this.normals, this.uvs);
    }

    /**
     * The same geometry for the geometry modifiers, made when one asks for it, with only the faces that can be seen.
     *
     * @param last the one of another angle with the same skin, which most of the time has the same faces, or {@code null}
     */
    GeometryMesh getFaces(String bone, GeometryMesh last, LimbSkin skin, int textureWidth, int textureHeight)
    {
        return this.faces.computeIfAbsent(skin, (key) ->
        {
            boolean[] seen = SeenFaces.of(this.mesh.getBounds(), skin);
            LimbTriangles bent = new LimbTriangles(this.positions, this.normals, this.uvs, this.getPieces()).only(seen);
            float[] rest = LimbTriangles.pick(this.mesh.createRest(), seen);
            GeometryMesh faces = last == null ? null : last.reshape(bent.positions(), bent.normals(), bent.uvs(), rest);

            return faces == null ? GeometryMesh.ofTriangles(bone, bent.positions(), bent.normals(), bent.uvs(), bent.pieces(), rest, textureWidth, textureHeight) : faces;
        });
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
        this.faces.clear();
        this.keys = null;
    }
}
