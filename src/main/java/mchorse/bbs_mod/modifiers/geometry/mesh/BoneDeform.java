package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;

import org.joml.Matrix4f;

/**
 * What the geometry modifiers do to the faces of a bone in one draw. It is read and never changed, so it goes with the pose to the draws that wait. Zero-UI.
 *
 * @param toRoot from the space of the faces to the one of the root of the form, as the bone is posed
 * @param key    everything it depends on
 */
public record BoneDeform(GeometryChain chain, Matrix4f toRoot, GeometryKey key)
{
    /** @return the deform, or {@code null} when the chain has nothing to ask of the faces, or the bone is flattened and there is no way back */
    public static BoneDeform of(GeometryChain chain, Matrix4f toRoot)
    {
        if (chain == null || !chain.needsMesh() || !new Matrix4f(toRoot).invert().isFinite())
        {
            return null;
        }

        GeometryKey key = new GeometryKey().add(toRoot).add(chain.matrix() == null);

        for (GeometryDeform deform : chain.deforms())
        {
            key.add(deform.getClass().getName());

            if (deform instanceof MeshDeform mesh)
            {
                mesh.key(key);
            }
            else if (chain.matrix() == null)
            {
                key.add(deform.matrix());
            }
        }

        return new BoneDeform(chain, new Matrix4f(toRoot), key);
    }

    /** Whether the points are moved. If not, only some cells are left out, and the matrix of the chain does the rest when it is drawn. */
    public boolean moves()
    {
        return this.chain.matrix() == null;
    }
}
