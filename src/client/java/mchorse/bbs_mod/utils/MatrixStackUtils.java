package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.utils.joml.Vectors;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayDeque;
import java.util.Deque;

public class MatrixStackUtils
{
    private static Matrix3f normal = new Matrix3f();
    private static Matrix3f billboardView = new Matrix3f();

    private static final Deque<MatrixSnapshot> snapshots = new ArrayDeque<>();

    private record MatrixSnapshot(GpuBufferSlice projection, ProjectionType type, Matrix3f inverse)
    {}

    public static void scaleStack(MatrixStack stack, float x, float y, float z)
    {
        stack.peek().getPositionMatrix().scale(x, y, z);
        stack.peek().getNormalMatrix().scale(x < 0F ? -1F : 1F, y < 0F ? -1F : 1F, z < 0F ? -1F : 1F);
    }

    public static void billboard(MatrixStack stack)
    {
        Matrix4f position = stack.peek().getPositionMatrix();
        Vector3f scale = Vectors.TEMP_3F;

        position.getScale(scale);

        BBSRendering.getModelViewMatrix().get3x3(billboardView);
        billboardView.invert();

        position.m00(billboardView.m00()).m01(billboardView.m01()).m02(billboardView.m02());
        position.m10(billboardView.m10()).m11(billboardView.m11()).m12(billboardView.m12());
        position.m20(billboardView.m20()).m21(billboardView.m21()).m22(billboardView.m22());

        position.scale(scale);

        stack.peek().getNormalMatrix().identity();
    }

    public static void cacheMatrices()
    {
        /* Cache the global stuff */
        snapshots.push(new MatrixSnapshot(RenderSystem.getProjectionMatrixBuffer(), RenderSystem.getProjectionType(), new Matrix3f(InverseView.get())));

        Matrix4fStack renderStack = RenderSystem.getModelViewStack();

        renderStack.pushMatrix();
        renderStack.identity();
    }

    public static void restoreMatrices()
    {
        /* Return back to projection */
        MatrixSnapshot snapshot = snapshots.pop();
        RenderSystem.setProjectionMatrix(snapshot.projection(), snapshot.type());
        InverseView.set(snapshot.inverse());

        Matrix4fStack renderStack = RenderSystem.getModelViewStack();

        renderStack.popMatrix();
    }

    public static void applyTransform(MatrixStack stack, Transform transform)
    {
        stack.translate(transform.translate.x, transform.translate.y, transform.translate.z);

        if (transform.pivot.x != 0F || transform.pivot.y != 0F || transform.pivot.z != 0F)
        {
            stack.translate(transform.pivot.x, transform.pivot.y, transform.pivot.z);
        }

        stack.multiply(transform.createRotation());
        scaleStack(stack, transform.scale.x, transform.scale.y, transform.scale.z);

        if (transform.pivot.x != 0F || transform.pivot.y != 0F || transform.pivot.z != 0F)
        {
            stack.translate(-transform.pivot.x, -transform.pivot.y, -transform.pivot.z);
        }
    }

    /** Same, for a matrix that stretches: the normals are turned as the faces are, and whoever writes them is told that they do not keep their length. */
    public static void deform(MatrixStack stack, Matrix4f matrix)
    {
        Matrix3f normals = new Matrix3f(stack.peek().getNormalMatrix()).mul(matrix.normal(new Matrix3f()));

        stack.multiplyPositionMatrix(matrix);
        /* The stack makes them again from all its matrix, without the turns that are only in the ones of the normals */
        stack.peek().getNormalMatrix().set(normals);
    }

    /**
     * Changes the shape of what is drawn next, from outside of all that placed it.
     *
     * @param matrix in the space the stack started in; {@code null} for nothing
     */
    public static void stretch(MatrixStack stack, Matrix4f matrix)
    {
        if (matrix != null)
        {
            Matrix4f position = new Matrix4f(matrix).mul(stack.peek().getPositionMatrix());
            Matrix3f normals = matrix.normal(new Matrix3f()).mul(stack.peek().getNormalMatrix());

            /* The stack has to know that its normals do not keep their length any more */
            stack.multiplyPositionMatrix(matrix);
            stack.peek().getPositionMatrix().set(position);
            stack.peek().getNormalMatrix().set(normals);
        }
    }

    public static void multiply(MatrixStack stack, Matrix4f matrix)
    {
        normal.set(matrix);
        normal.getScale(Vectors.TEMP_3F);

        Vectors.TEMP_3F.x = Vectors.TEMP_3F.x == 0F ? 0F : 1F / Vectors.TEMP_3F.x;
        Vectors.TEMP_3F.y = Vectors.TEMP_3F.y == 0F ? 0F : 1F / Vectors.TEMP_3F.y;
        Vectors.TEMP_3F.z = Vectors.TEMP_3F.z == 0F ? 0F : 1F / Vectors.TEMP_3F.z;

        normal.scale(Vectors.TEMP_3F);

        stack.peek().getPositionMatrix().mul(matrix);
        stack.peek().getNormalMatrix().mul(normal);
    }

    public static void scaleBack(MatrixStack matrices)
    {
        Matrix4f position = matrices.peek().getPositionMatrix();

        float scaleX = (float) Math.sqrt(position.m00() * position.m00() + position.m10() * position.m10() + position.m20() * position.m20());
        float scaleY = (float) Math.sqrt(position.m01() * position.m01() + position.m11() * position.m11() + position.m21() * position.m21());
        float scaleZ = (float) Math.sqrt(position.m02() * position.m02() + position.m12() * position.m12() + position.m22() * position.m22());

        float max = Math.max(scaleX, Math.max(scaleY, scaleZ));

        position.m00(position.m00() / max);
        position.m10(position.m10() / max);
        position.m20(position.m20() / max);

        position.m01(position.m01() / max);
        position.m11(position.m11() / max);
        position.m21(position.m21() / max);

        position.m02(position.m02() / max);
        position.m12(position.m12() / max);
        position.m22(position.m22() / max);
    }

    public static Matrix4f stripScale(Matrix4f matrix)
    {
        Matrix4f m = new Matrix4f(matrix);

        float sx = (float) Math.sqrt(m.m00() * m.m00() + m.m01() * m.m01() + m.m02() * m.m02());
        float sy = (float) Math.sqrt(m.m10() * m.m10() + m.m11() * m.m11() + m.m12() * m.m12());
        float sz = (float) Math.sqrt(m.m20() * m.m20() + m.m21() * m.m21() + m.m22() * m.m22());

        if (sx != 0F)
        {
            m.m00(m.m00() / sx);
            m.m01(m.m01() / sx);
            m.m02(m.m02() / sx);
        }

        if (sy != 0F)
        {
            m.m10(m.m10() / sy);
            m.m11(m.m11() / sy);
            m.m12(m.m12() / sy);
        }

        if (sz != 0F)
        {
            m.m20(m.m20() / sz);
            m.m21(m.m21() / sz);
            m.m22(m.m22() / sz);
        }

        return m;
    }

    /**
     * {@link net.minecraft.client.render.VertexConsumer#vertex(Matrix4f, float, float, float)} for the
     * current {@link net.minecraft.client.gui.DrawContext} stack.
     */
    public static Matrix4f guiDrawMatrix(Matrix3x2fc matrix)
    {
        return new Matrix4f(
            matrix.m00(), matrix.m01(), 0F, 0F,
            matrix.m10(), matrix.m11(), 0F, 0F,
            0F,           0F,           1F, 0F,
            matrix.m20(), matrix.m21(), 0F, 1F
        );
    }
}
