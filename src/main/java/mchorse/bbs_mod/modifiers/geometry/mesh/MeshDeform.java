package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;

import org.joml.Matrix4f;

/**
 * A deform that needs the points of the faces, or to leave some of them out. With a {@link #matrix} it only chooses cells, and {@link #move} is not called.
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

    /** Whether the cells move apart from each other, so they cannot share their points. */
    default boolean splits()
    {
        return false;
    }

    /** Moves the points of a bone, all in one call. */
    default void move(GeometryPoints points)
    {}

    /** Whether it leaves some cells out, so {@link #keeps} has to be asked. */
    default boolean choosesCells()
    {
        return false;
    }

    /** Whether a cell is drawn. */
    default boolean keeps(GeometryCell cell)
    {
        return true;
    }

    /** Writes everything the result depends on, besides the bone: a mesh is used again only when it is the same. */
    void key(GeometryKey key);
}
