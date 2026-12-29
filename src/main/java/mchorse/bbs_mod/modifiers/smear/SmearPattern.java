package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMask;

import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * Where on the noise of a dissolve each block looks at: the noise is moved, turned and stretched, so the blocks that go together can be lines and not only spots. The blocks stay the ones they
 * are: each one looks at a single place, and is there or gone as a whole. Zero-UI.
 *
 * @param position on the axes of the limb, in texels
 * @param turn     from the axes of the limb to the ones of the noise
 * @param scale    how many blocks a cell of the noise takes on each of its axes
 * @param stagger  how far the rows of cells slide along each axis, each one its own way, in cells: with none all of them start and end at the same places, as bricks do
 */
record SmearPattern(Vector3f position, Matrix3f turn, Vector3f scale, Vector3f stagger)
{
    static final SmearPattern NONE = new SmearPattern(new Vector3f(), new Matrix3f(), new Vector3f(1F), new Vector3f());

    /** Cells smaller than a block are not seen. It is not less, as the blocks of a face would not be in the first cell in depth any more ({@link #ASIDE}). */
    static final float MIN_SCALE = 0.1F;
    static final float MAX_SCALE = 1000F;
    /** The middle of a block of something half a texel bigger than the limb is right between two places, and the rounding would say another one in each frame. */
    private static final float ASIDE = 1F / 32F;
    /** Between the patterns of the six ways a face can look at. */
    private static final int APART = 4096;
    /** Between the cells one behind another. */
    private static final int DEEPER = 7919;
    /** Between how the rows slide along each axis; they go with the seed. */
    private static final int SLIDES = 104729;

    /**
     * @param rotation in degrees, as the one of a transform
     * @param stagger  how far the rows slide along each axis, in cells
     * @param auto     whether each axis slides by how stretched it is too: nothing with no stretch, and almost a cell with a lot of it. It never goes by which axis is the longest, as the pattern
     *                 would jump when another one is
     */
    static SmearPattern of(Vector3f position, Vector3f rotation, Vector3f scale, Vector3f stagger, boolean auto)
    {
        Vector3f size = new Vector3f(clamp(scale.x), clamp(scale.y), clamp(scale.z));
        Matrix3f turn = new Matrix3f().rotationZYX(MathUtils.toRad(rotation.z), MathUtils.toRad(rotation.y), MathUtils.toRad(rotation.x)).transpose();

        return new SmearPattern(position, turn, size, auto ? new Vector3f(slide(size.x), slide(size.y), slide(size.z)).add(stagger) : stagger);
    }

    private static float clamp(float scale)
    {
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
    }

    private static float slide(float scale)
    {
        return 1F - 1F / Math.max(1F, scale);
    }

    private static int cell(float at)
    {
        return (int) Math.floor(at);
    }

    /** How far a row slides, by the cells it is at on the other two axes. */
    private static float slide(float stagger, float a, float b, int axis, int seed)
    {
        return stagger == 0F ? 0F : stagger * TextureTweenMask.blockNoise(cell(a), cell(b), seed + (axis + 1) * SLIDES);
    }

    /**
     * @param point  the middle of a block on the limb at rest, in texels
     * @param size   the side of a block, in texels
     * @param across the axis its face looks along. How deep the block is does not count: a skin and the clothes over it lose the same ones
     * @param side   which of the six ways its face looks at
     * @return the noise it falls on, 0 to 1
     */
    float noise(Vector3f point, float size, int across, int side, int seed)
    {
        Vector3f at = new Vector3f(point).sub(this.position).div(size);

        at.setComponent(across, 0F);
        at.add(ASIDE, ASIDE, ASIDE).mul(this.turn).div(this.scale);

        /* One after another: what slid along an axis goes whole along the next one, and is not broken by it */
        at.x += slide(this.stagger.x, at.y, at.z, 0, seed);
        at.y += slide(this.stagger.y, at.z, at.x, 1, seed);
        at.z += slide(this.stagger.z, at.x, at.y, 2, seed);

        return TextureTweenMask.blockNoise(cell(at.get((across + 1) % 3)) + side * APART, cell(at.get((across + 2) % 3)), seed + cell(at.get(across)) * DEEPER);
    }

    void key(GeometryKey key)
    {
        key.add(this.position).add(this.scale).add(this.stagger);

        for (int column = 0; column < 3; column++)
        {
            for (int row = 0; row < 3; row++)
            {
                key.add(this.turn.get(column, row));
            }
        }
    }
}
