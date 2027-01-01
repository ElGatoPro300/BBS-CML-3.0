package mchorse.bbs_mod.platform;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;

import org.joml.Vector3fc;

/** The faces of the cubes of the models of the game. */
public final class CuboidFaces
{
    private CuboidFaces()
    {}

    public static ModelPart.Vertex[] corners(ModelPart.Polygon quad)
    {
        return quad.vertices();
    }

    public static Vector3fc normal(ModelPart.Polygon quad)
    {
        return quad.normal();
    }

    public static float x(ModelPart.Vertex corner)
    {
        return corner.x();
    }

    public static float y(ModelPart.Vertex corner)
    {
        return corner.y();
    }

    public static float z(ModelPart.Vertex corner)
    {
        return corner.z();
    }

    public static float u(ModelPart.Vertex corner)
    {
        return corner.u();
    }

    public static float v(ModelPart.Vertex corner)
    {
        return corner.v();
    }

    /** The turn and the place of a part. */
    public static float[] place(PartPose pose)
    {
        return new float[] {pose.xRot(), pose.yRot(), pose.zRot(), pose.x(), pose.y(), pose.z()};
    }
}
