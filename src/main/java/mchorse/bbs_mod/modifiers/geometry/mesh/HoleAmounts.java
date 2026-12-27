package mchorse.bbs_mod.modifiers.geometry.mesh;

/**
 * How many of the blocks of a {@link HolePicture} are gone in one draw: all that changes from one copy of a form to another, and from one frame to the next. Zero-UI.
 *
 * @param even how many of them are gone everywhere, 0 to 1
 * @param most the most of {@code grid} that counts, 0 to 1
 * @param grid how many more are gone in each place of the box of the picture, {@link #SIDE} along each axis and with x first; {@code null} when they are the same everywhere. Between two places
 *             it goes straight from one to the other. It can be under 0 or over the most
 */
public record HoleAmounts(float even, float most, float[] grid)
{
    /** The end of a smear changes softly over a limb: with these places less than one block of each thousand is decided in another way. */
    public static final int SIDE = 5;
    public static final int COUNT = SIDE * SIDE * SIDE;
    /** For a picture that has how many are gone in it ({@link HolePicture#baked}). */
    public static final HoleAmounts BAKED = new HoleAmounts(1F, 0F, null);

    /**
     * How many are gone in a place of the box, as the programs find it.
     *
     * @param x where it is along the box, 0 to 1, and so are the others
     */
    float at(float x, float y, float z)
    {
        if (this.grid == null)
        {
            return this.even;
        }

        float[] place = {x * (SIDE - 1), y * (SIDE - 1), z * (SIDE - 1)};
        int[] low = new int[3];
        float gone = 0F;

        for (int axis = 0; axis < 3; axis++)
        {
            low[axis] = Math.min((int) place[axis], SIDE - 2);
        }

        for (int corner = 0; corner < 8; corner++)
        {
            float part = 1F;
            int at = 0;

            for (int axis = 2; axis >= 0; axis--)
            {
                int step = corner >> axis & 1;
                float along = place[axis] - low[axis];

                part *= step == 1 ? along : 1F - along;
                at = at * SIDE + low[axis] + step;
            }

            gone += part * this.grid[at];
        }

        return Math.max(this.even, Math.min(this.most, gone));
    }
}
