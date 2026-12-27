package mchorse.bbs_mod.modifiers.geometry.mesh;

/**
 * What is done to some faces, with the blocks that are left out of them told apart: whoever draws them leaves out the pixels, and the faces are only cut as much as their shape needs. It is read and
 * never changed, so it goes with the pose to the draws that wait. Zero-UI.
 *
 * @param order which blocks are left out
 * @param shape the rest of what is done to them, or {@code null} for nothing
 */
public record HoledFaces(HoleOrder order, BoneDeform shape)
{
    /**
     * @param deform what is done to the faces, or {@code null}. How a joint bends them does not count: their blocks are looked for with the joint straight
     * @return {@code null} when no blocks are left out, or that cannot be told apart
     */
    public static HoledFaces of(BoneDeform deform)
    {
        return of(deform, false);
    }

    /** The same for faces that are given as the joint has them, as the game writes the ones of an armor. */
    public static HoledFaces ofBent(BoneDeform deform)
    {
        return of(deform, true);
    }

    private static HoledFaces of(BoneDeform deform, boolean bent)
    {
        HoleOrder order = deform == null ? null : HoleOrder.of(deform, bent);

        return order == null ? null : new HoledFaces(order, deform.shape());
    }
}
