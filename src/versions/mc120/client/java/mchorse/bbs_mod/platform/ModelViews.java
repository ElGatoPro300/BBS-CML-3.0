package mchorse.bbs_mod.platform;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

/** The stack the model view matrix of the game is taken from. It has no effect until {@link RenderSystem#applyModelViewMatrix()}. */
public final class ModelViews
{
    private ModelViews()
    {}

    /** @return the matrix on top, which is not to be kept */
    public static Matrix4f get()
    {
        return RenderSystem.getModelViewStack().last().pose();
    }

    public static void set(Matrix4f matrix)
    {
        get().set(matrix);
    }

    public static void push()
    {
        RenderSystem.getModelViewStack().pushPose();
    }

    public static void pop()
    {
        RenderSystem.getModelViewStack().popPose();
    }

    public static void identity()
    {
        RenderSystem.getModelViewStack().setIdentity();
    }

    public static void pushIdentity()
    {
        push();
        identity();
    }

    public static void mul(Matrix4f matrix)
    {
        get().mul(matrix);
    }

    /** Gives the programs the matrix on top. */
    public static void apply()
    {
        RenderSystem.applyModelViewMatrix();
    }

    /** Takes off what {@link #push} put, and gives the programs the matrix they had, which here can be another one than the one of the stack. */
    public static void popTo(Matrix4f applied)
    {
        pop();
        push();
        set(applied);
        RenderSystem.applyModelViewMatrix();
        pop();
    }
}
