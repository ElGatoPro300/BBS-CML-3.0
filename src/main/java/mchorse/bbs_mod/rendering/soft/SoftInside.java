package mchorse.bbs_mod.rendering.soft;

/**
 * Whether a point lies inside the box around a piece of geometry. Used to know when the camera is inside a soft limb:
 * from there the faces it sees are the back faces of the limb, which a one-sided soft draw would cull. Pure Java.
 */
public final class SoftInside
{
    private SoftInside()
    {}

    /**
     * @param boxes  boxes as min x, y, z then max x, y, z (six floats each); an empty box has its minimum above its maximum
     * @param offset where the box starts in {@code boxes}
     * @param margin how far outside the box still counts as inside
     */
    public static boolean contains(float x, float y, float z, float[] boxes, int offset, float margin)
    {
        return x >= boxes[offset] - margin && x <= boxes[offset + 3] + margin
            && y >= boxes[offset + 1] - margin && y <= boxes[offset + 4] + margin
            && z >= boxes[offset + 2] - margin && z <= boxes[offset + 5] + margin;
    }
}
