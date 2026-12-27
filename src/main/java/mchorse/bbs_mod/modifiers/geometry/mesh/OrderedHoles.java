package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix4f;

/**
 * A deform that moves nothing and leaves blocks out one after another, always in the same order: the bigger its {@link #amount} is, the more of them are gone. The order alone is enough to draw them
 * ({@link HolePicture}), so all the copies of a form can share it. Zero-UI.
 */
public interface OrderedHoles extends MeshDeform
{
    /** Nothing is moved. It is never changed. */
    Matrix4f STILL = new Matrix4f();

    /** How many of the blocks are gone, 0 to 1. */
    float amount();

    /** @return the block is gone when {@link #amount} is more than this, 0 to 1 */
    float order(GeometryBlock block, BoneDeform bone);

    /** @return what the order depends on, besides the block; {@code null} when it changes with the pose */
    GeometryKey orderKey(BoneDeform bone);

    @Override
    default Matrix4f matrix()
    {
        return STILL;
    }

    @Override
    default boolean choosesBlocks()
    {
        return true;
    }

    @Override
    default boolean keeps(GeometryBlock block, BoneDeform bone)
    {
        return this.order(block, bone) >= this.amount();
    }

    @Override
    default GeometryKey pattern(BoneDeform bone)
    {
        GeometryKey order = this.orderKey(bone);

        return order == null ? null : order.add(this.amount());
    }
}
