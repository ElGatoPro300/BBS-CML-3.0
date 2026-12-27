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
}
