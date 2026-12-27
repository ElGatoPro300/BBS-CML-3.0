package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A deform that moves nothing and leaves blocks out one after another, always in the same order: the bigger its {@link #amount} is, the more of them are gone. The order alone is enough to draw them
 * ({@link HolePicture}), so all the copies of a form can share it. Nobody cuts the faces for it: who draws them leaves out the pixels. Zero-UI.
 */
public interface OrderedHoles extends MeshDeform
{
    /** Nothing is moved. It is never changed. */
    Matrix4f STILL = new Matrix4f();

    /**
     * How many blocks there are along an edge. It may only look at the edge, so the faces that share it have the same ones.
     *
     * @return from 1 to {@link GeometryMesh#MAX_PARTS}
     */
    int blocks(GeometryEdge edge);

    /** How many of the blocks are gone where most of them are, 0 to 1. */
    float amount();

    /** Whether as many are gone everywhere. */
    default boolean isEven()
    {
        return true;
    }

    /**
     * @param point where it is looked at, in the space of the root of the form and before anything is moved
     * @return how many of the blocks are gone there, if it is not even: none under 0, and {@link #amount} over it
     */
    default float amountAt(Vector3f point)
    {
        return this.amount();
    }

    /** @return the block is gone when more than this are, 0 to 1 */
    float order(GeometryBlock block, BoneDeform bone);

    /** @return what the order depends on, besides the block and how the joint of the bone is */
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
    default OrderedHoles holes()
    {
        return this;
    }

    @Override
    default MeshDeform shape()
    {
        return null;
    }
}
