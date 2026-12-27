package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryBlock;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryEdge;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.utils.AABB;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMask;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Leaves out blocks of the end of a smear, more of them the nearer they are to it. The pattern is stuck to the limb, as the one of {@link SmearNoise}. Zero-UI.
 *
 * @param amount how many are gone at the very end, 0 to 1
 * @param start  how far from the leading side it starts, 0 to 1
 * @param size   the side of a block, in texels
 */
public record SmearDissolve(float amount, float start, float size, int seed)
{
    public static final SmearDissolve NONE = new SmearDissolve(0F, 0F, 1F, 0);

    /** A size smaller than this is this one. */
    private static final float MIN_SIZE = 0.25F;
    /** How thick something thin is at most, in blocks: a sword is a texel, and what is worn over it a little more. */
    private static final double THIN = 1.5D / GeometryEdge.TEXELS;
    /** Between the patterns of the six ways a face can look at. */
    private static final int APART = 4096;
    /** The middle of a block of something half a texel bigger than the limb is right between two places, and the rounding would say another one in each frame. */
    private static final float ASIDE = 1F / 32F;

    public SmearDissolve
    {
        size = Math.max(size, MIN_SIZE);
    }

    public boolean isNone()
    {
        return !(this.amount > 0F && this.start < 1F);
    }

    /** How many blocks there are along an edge. They grow until there are not too many. */
    int blocks(GeometryEdge edge)
    {
        float blocks = edge.texels() / this.size;

        while (blocks > GeometryMesh.MAX_PARTS + 0.5F)
        {
            blocks *= 0.5F;
        }

        /* A half goes down: a layer of clothes is half a texel longer than its texels when they are not known */
        return Math.max(1, (int) Math.ceil(blocks - 0.501F));
    }

    /**
     * @param behind how far to the end of the smear a block is, 0 to 1
     * @return how many of the blocks there are gone: none up to 0, and {@link #amount} at most
     */
    float part(float behind)
    {
        return (behind - this.start) / (1F - this.start) * this.amount;
    }

    /**
     * It goes by the place of the block on the side of the limb it is on, and not by its face: a skin and the clothes over it lose the same blocks, or the holes
     * of one would be covered by the other.
     *
     * @param point  the middle of the block on the limb at rest
     * @param normal where its face looks there
     * @param box    the one of the limb. Both sides of something thin lose the same blocks: with one hole behind another there would be almost none to see through
     * @return the block is gone when more than this are, 0 to 1
     */
    private float noise(Vector3f point, Vector3f normal, AABB box)
    {
        int across = new Vector3f(normal).absolute().maxComponent();
        double thickness = across == 0 ? box.w : across == 1 ? box.h : box.d;
        int side = across * 2 + (normal.get(across) < 0F && thickness > THIN ? 1 : 0);

        return TextureTweenMask.blockNoise(this.place(point, (across + 1) % 3) + side * APART, this.place(point, (across + 2) % 3), this.seed);
    }

    /**
     * @param sticks whether what hangs from a limb loses the blocks the limb has there
     * @return the block is gone when more than this are, 0 to 1
     */
    float order(GeometryBlock block, BoneDeform bone, boolean sticks)
    {
        BoneDeform limb = sticks && bone.limb() != null ? bone.limb() : bone;
        Vector3f point = new Vector3f();
        Vector3f normal = new Vector3f();

        if (block.rest() == null || limb != bone)
        {
            bone.toRoot().transformPosition(block.centre(), point);
            bone.toRoot().transformDirection(block.normal(), normal);
            limb.rest(point, normal);
        }
        else
        {
            point.set(block.rest().point());
            normal.set(block.rest().normal());
        }

        return this.noise(point, normal, limb.body().box());
    }

    private int place(Vector3f point, int axis)
    {
        return (int) Math.floor(point.get(axis) * GeometryEdge.TEXELS / this.size + ASIDE);
    }

    void key(GeometryKey key)
    {
        this.orderKey(key);
        key.add(this.amount).add(this.start);
    }

    /** Writes what the pattern depends on, whatever it is on. */
    private void orderKey(GeometryKey key)
    {
        key.add(this.size).add(this.seed);
    }

    /**
     * @param sticks as in {@link #order}
     * @return what the order of the blocks of something depends on, or {@code null} when it changes with the pose
     */
    GeometryKey orderKey(BoneDeform bone, boolean sticks)
    {
        BoneDeform on = sticks && bone.limb() != null ? bone.limb() : bone;

        /* Where something is on a limb that bends */
        if (on != bone && on.body().rest() != null)
        {
            return null;
        }

        GeometryKey key = new GeometryKey().add(new Matrix4f(on.toBody()).mul(on.toRoot())).add(on != bone);
        AABB box = on.body().box();

        /* All that counts of the box, which is another one with each angle of a joint */
        key.add(box.w > THIN).add(box.h > THIN).add(box.d > THIN);
        this.orderKey(key);

        return key;
    }
}
