package mchorse.bbs_mod.platform;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;

/** How a projection orders what is drawn with it. */
public final class ProjectionKind
{
    public static final ProjectionKind ORTHOGRAPHIC = new ProjectionKind(VertexSorting.ORTHOGRAPHIC_Z);
    public static final ProjectionKind PERSPECTIVE = new ProjectionKind(VertexSorting.DISTANCE_TO_ORIGIN);
    /** A scene drawn inside of the interface, with its own camera. */
    public static final ProjectionKind SCENE = ORTHOGRAPHIC;

    /** The one the interface is left with after a scene of its own. */
    public static final ProjectionKind SCREEN = SCENE;

    private final VertexSorting sorting;

    private ProjectionKind(VertexSorting sorting)
    {
        this.sorting = sorting;
    }

    /** @return the one to put back after a draw in the interface */
    public static ProjectionKind current()
    {
        return ORTHOGRAPHIC;
    }

    /** @return the one that is set now */
    public static ProjectionKind exact()
    {
        return new ProjectionKind(RenderSystem.getVertexSorting());
    }

    public void set(Matrix4f projection)
    {
        RenderSystem.setProjectionMatrix(projection, this.sorting);
    }
}
