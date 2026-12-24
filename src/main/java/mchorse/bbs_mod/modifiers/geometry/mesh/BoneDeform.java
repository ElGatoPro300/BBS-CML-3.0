package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;

/**
 * What the geometry modifiers do to the faces of a bone in one draw. It is read and never changed, so it goes with the pose to the draws that wait. Zero-UI.
 *
 * @param toRoot  from the space of the faces to the one of the root of the form, as the bone is posed
 * @param toFaces the way back
 * @param body    what the faces are of: a point is on one side of it or on the other
 * @param key     everything it depends on
 */
public record BoneDeform(GeometryChain chain, Matrix4f toRoot, Matrix4f toFaces, GeometryPiece.Part body, GeometryKey key)
{
    /**
     * @param body what the faces are of, or {@code null} when it was not measured
     * @return the deform, or {@code null} when the chain has nothing to ask of the faces, or the bone is flattened and there is no way back
     */
    public static BoneDeform of(GeometryChain chain, Matrix4f toRoot, GeometryPiece.Part body)
    {
        if (chain == null || body == null || !chain.needsMesh())
        {
            return null;
        }

        Matrix4f toFaces = new Matrix4f(toRoot).invert();

        if (!toFaces.isFinite())
        {
            return null;
        }

        AABB box = body.box();
        GeometryKey key = new GeometryKey().add(toRoot).add(chain.matrix() == null).add(body.matrix())
            .add((float) box.x).add((float) box.y).add((float) box.z).add((float) box.w).add((float) box.h).add((float) box.d);

        for (GeometryDeform deform : chain.deforms())
        {
            key.add(deform.getClass().getName());

            if (deform instanceof MeshDeform mesh)
            {
                mesh.key(key);
            }

            /* What comes after one that moves the points is written on them too, and so is its matrix */
            if (chain.matrix() == null && deform.matrix() != null)
            {
                key.add(deform.matrix());
            }
        }

        return new BoneDeform(chain, new Matrix4f(toRoot), toFaces, body, key);
    }

    /** Whether the points are moved. If not, only some cells are left out, and the matrix of the chain does the rest when it is drawn. */
    public boolean moves()
    {
        return this.chain.matrix() == null;
    }
}
