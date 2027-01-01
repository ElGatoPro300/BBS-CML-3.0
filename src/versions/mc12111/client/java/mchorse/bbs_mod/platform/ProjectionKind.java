package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSRendering;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

/** How the game sorts what is translucent under a projection. */
public final class ProjectionKind
{
    public static final ProjectionKind ORTHOGRAPHIC = new ProjectionKind(ProjectionType.ORTHOGRAPHIC);
    public static final ProjectionKind PERSPECTIVE = new ProjectionKind(ProjectionType.PERSPECTIVE);

    /** The one of the scenes that are drawn apart from the world. */
    public static final ProjectionKind SCENE = PERSPECTIVE;

    /** The one the interface is left with after a scene of its own. */
    public static final ProjectionKind SCREEN = ORTHOGRAPHIC;

    private final ProjectionType type;

    private ProjectionKind(ProjectionType type)
    {
        this.type = type;
    }

    public static ProjectionKind current()
    {
        return exact();
    }

    public static ProjectionKind exact()
    {
        return RenderSystem.getProjectionType() == ProjectionType.PERSPECTIVE ? PERSPECTIVE : ORTHOGRAPHIC;
    }

    public void set(Matrix4f projection)
    {
        BBSRendering.setProjectionMatrix(projection, this.type);
    }
}
