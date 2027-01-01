package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.InverseView;

import net.minecraft.client.Camera;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

/** What the matrices of the draws do in another way in each version of the game. */
public final class Poses
{
    private Poses()
    {}

    /** Multiplies the matrix of the stack. The game turns the normals with it too. */
    public static void mul(PoseStack stack, Matrix4f matrix)
    {
        stack.mulPose(matrix);
    }

    /** What undoes the view of the camera, for what always faces it. */
    public static Matrix4f inverseView()
    {
        return new Matrix4f(InverseView.get()).mul(RenderSystem.getModelViewMatrix());
    }

    /** The whole way of a vertex to the camera: the matrix of the stack does not have the view in it. */
    public static Matrix4f modelView(Matrix4f matrix)
    {
        return new Matrix4f(RenderSystem.getModelViewMatrix()).mul(matrix);
    }

    /** How the camera is turned. */
    public static Quaternionf turn(Camera camera)
    {
        return camera.rotation();
    }

    /** @param normal where the turned normal goes */
    public static void normal(PoseStack.Pose pose, float x, float y, float z, Vector3f normal)
    {
        pose.transformNormal(x, y, z, normal);
    }
}
