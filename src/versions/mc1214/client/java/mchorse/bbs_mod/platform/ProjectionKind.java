package mchorse.bbs_mod.platform;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

/** How a projection orders what is drawn with it. */
public final class ProjectionKind
{
    public static final ProjectionKind ORTHOGRAPHIC = new ProjectionKind(ProjectionType.ORTHOGRAPHIC);
    public static final ProjectionKind PERSPECTIVE = new ProjectionKind(ProjectionType.PERSPECTIVE);
    /** A scene drawn inside of the interface, with its own camera. */
    public static final ProjectionKind SCENE = PERSPECTIVE;

    /** The one the interface is left with after a scene of its own. */
    public static final ProjectionKind SCREEN = SCENE;

    private final ProjectionType type;

    private ProjectionKind(ProjectionType type)
    {
        this.type = type;
    }

    /** @return the one to put back after a draw in the interface */
    public static ProjectionKind current()
    {
        return exact();
    }

    /** @return the one that is set now */
    public static ProjectionKind exact()
    {
        return RenderSystem.getProjectionType() == ProjectionType.PERSPECTIVE ? PERSPECTIVE : ORTHOGRAPHIC;
    }

    public void set(Matrix4f projection)
    {
        RenderSystem.setProjectionMatrix(projection, this.type);
    }
}
