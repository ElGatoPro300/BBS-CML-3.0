package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryChains;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryDriver;

import org.joml.Vector3f;

/**
 * The shape the modifiers before some lines give the form, which is where those leave from. Zero-UI.
 *
 * @param mesh whether the points of the form are moved one by one; if not, it goes with a matrix
 */
record MotionLineShape(GeometryChains chains, boolean mesh)
{
    /**
     * @param part  what the point is of
     * @param point in the space of the root of the form, as it is posed
     * @return where that point is drawn, or {@code null} when nothing is done to it
     */
    Vector3f place(GeometryPiece.Part part, Vector3f point)
    {
        GeometryChain chain = this.chains.bone(part.bone());

        if (chain == null || !this.mesh && chain.nearest() == null)
        {
            return null;
        }

        return this.mesh ? GeometryDriver.place(chain, part, new Vector3f(point)) : chain.nearest().transformPosition(point, new Vector3f());
    }
}
