package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;

import org.joml.Matrix4f;

import java.util.List;

/**
 * A deform that needs the points of the faces, or to leave parts of them out. With a {@link #matrix} it only chooses blocks, and {@link #move} is not called.
 * It belongs to one piece and one draw, and it is asked about every bone of the piece. Zero-UI.
 */
public interface MeshDeform extends GeometryDeform
{
    @Override
    default boolean needsMesh()
    {
        return true;
    }

    @Override
    default Matrix4f matrix()
    {
        return null;
    }

    /**
     * How many parts an edge needs; 1 leaves it as it is. It may only look at the edge, so the faces that share it are cut alike. It is taken up to a power
     * of 2, {@link GeometryMesh#MAX_PARTS} at most.
     *
     * @param bone the bone of the edge that is asked about
     */
    default int cuts(GeometryEdge edge, BoneDeform bone)
    {
        return 1;
    }

    /** The same as {@link #cuts}, without the ones that are only for the blocks to have their edge in its place. */
    default int shapeCuts(GeometryEdge edge, BoneDeform bone)
    {
        return this.cuts(edge, bone);
    }

    /** Whether what hangs from a limb goes as the faces of the limb do ({@link BoneDeform#limb}). */
    default boolean sticks()
    {
        return false;
    }

    /** The most parts a block of a flat form is cut into. */
    default int mostParts()
    {
        return GeometryMesh.MAX_PARTS;
    }

    /** Whether the cells move apart from each other, so they cannot share their points. */
    default boolean splits()
    {
        return false;
    }

    /** Moves the points of a bone, all in one call. */
    default void move(GeometryPoints points)
    {}

    /** Whether it leaves some blocks out, so {@link #blocks} and {@link #keeps} have to be asked. */
    default boolean choosesBlocks()
    {
        return false;
    }

    /**
     * How many blocks there are along an edge. The edge is cut in as many parts, or in a multiple of them. As in {@link #cuts}, it may only look at the edge.
     *
     * @return from 1 to {@link GeometryMesh#MAX_PARTS}, or 0 to have one for each part it is cut into by the rest
     */
    default int blocks(GeometryEdge edge)
    {
        return 0;
    }

    /** Whether what is stuck to a limb loses the blocks the faces of the limb lose under it, and not the ones it would by itself. */
    default boolean sticksBlocks()
    {
        return false;
    }

    /**
     * What the blocks that are left out depend on, for one that goes by where they are on the bone at rest and not by where the bone is: they serve for every pose then. How the joint of the
     * bone is bent is not in it.
     *
     * @return {@code null} when they change with the pose
     */
    default GeometryKey pattern(BoneDeform bone)
    {
        return null;
    }

    /**
     * What it leaves out, for who leaves the pixels out when it draws the faces and does not cut them ({@link HoledFaces}).
     *
     * @return {@code null} when it leaves nothing out, or that cannot be told by an order
     */
    default OrderedHoles holes()
    {
        return null;
    }

    /**
     * The same with the bone they go by, for the ones of all that is done to some faces ({@link HoleOrder}).
     *
     * @param bent whether the faces are given as the joint of the bone has them, and not with it straight
     * @return whether they can be told by an order
     */
    default boolean addHoles(BoneDeform bone, boolean bent, List<HoleSource> out)
    {
        if (this.holes() == null)
        {
            return false;
        }

        out.add(HoleSource.of(this.holes(), bone, bent, null));

        return true;
    }

    /** @return the same without its {@link #holes}, which are told apart, or {@code null} when it does nothing else */
    default GeometryDeform shape()
    {
        return this;
    }

    /** Whether a block is drawn. */
    default boolean keeps(GeometryBlock block, BoneDeform bone)
    {
        return true;
    }

    /** Writes everything the result depends on, besides the bone: a mesh is used again only when it is the same. */
    void key(GeometryKey key);
}
