package mchorse.bbs_mod.graphics;

import org.joml.Matrix4f;
import org.joml.Vector2f;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * How the game keeps the depth of what it draws. Here it is the usual one of OpenGL: what is near has less depth, and an empty buffer
 * has 1. From 26.2 it is the other way around, so every depth test, clear and projection goes through this class.
 */
public final class DepthConvention
{
    /** Lets through what is as near as what is there, or nearer. */
    public static final int CLOSER_OR_EQUAL = GL11.GL_LEQUAL;

    /** Lets through what is nearer than what is there. */
    public static final int CLOSER = GL11.GL_LESS;

    /** Lets through what is farther than what is there. */
    public static final int FARTHER = GL11.GL_GREATER;

    /** The depth of an empty buffer. */
    public static final double FARTHEST = 1D;

    public static final double NEAREST = 0D;

    private DepthConvention()
    {}

    public static void depthCloserOrEqual()
    {
        GlState.depthFunc(CLOSER_OR_EQUAL);
    }

    /** Negative values bring the faces nearer. */
    public static void polygonOffset(float factor, float units)
    {
        GlState.polygonOffset(factor, units);
    }

    public static void clearDepth()
    {
        clear(GL11.GL_DEPTH_BUFFER_BIT);
    }

    /** @param mask the buffers of OpenGL to empty */
    public static void clear(int mask)
    {
        if ((mask & GL11.GL_DEPTH_BUFFER_BIT) != 0)
        {
            GL11.glClearDepth(FARTHEST);
        }

        GL11.glClear(mask);
    }

    /** Empties the depth of the framebuffer that is drawn in. */
    public static void clearDepthAttachment()
    {
        GL30.glClearBufferfv(GL30.GL_DEPTH, 0, new float[] {(float) FARTHEST});
    }

    public static Matrix4f perspective(Matrix4f matrix, float fov, float aspect, float near, float far)
    {
        return matrix.setPerspective(fov, aspect, near, far);
    }

    public static Matrix4f ortho(Matrix4f matrix, float left, float right, float bottom, float top, float near, float far)
    {
        return matrix.setOrtho(left, right, bottom, top, near, far);
    }

    /** The projection of a camera of the mod, as the game wants it. */
    public static Matrix4f fromClassic(Matrix4f classic)
    {
        return new Matrix4f(classic);
    }

    /** Undoes {@link #fromClassic(Matrix4f)}. */
    public static Matrix4f toClassic(Matrix4f projection)
    {
        return new Matrix4f(projection);
    }

    /** The two terms that turn a depth into the distance to the camera: {@code y / (depth + x)}. */
    public static Vector2f distanceTerms(Matrix4f projection)
    {
        return new Vector2f((projection.m22() - 1F) / 2F, projection.m32() / 2F);
    }
}
