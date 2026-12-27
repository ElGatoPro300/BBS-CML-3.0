package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.rendering.soft.SoftFaceMode;

import org.joml.Matrix4f;

import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

/**
 * Replays a soft mesh draw with the faces the policy asks for. Back faces are
 * drawn before front faces so a translucent shell shows its interior in order;
 * the winding is flipped for mirrored transforms so GL's "back" stays the face
 * that points away from the camera.
 */
public final class SoftFaceReplay
{
    /** Whether the draw that is running is one of a far and near pair of passes. */
    private static boolean sorting;

    private SoftFaceReplay()
    {}

    /** Whether the culling set now is the one of a pass of the far or the near faces: a mesh that turned it off would be drawn whole in both. */
    public static boolean isSorting()
    {
        return sorting;
    }

    /** Whether the transform mirrors the model, which inverts the winding. */
    public static boolean flipsWinding(Matrix4f modelView, Matrix4f position)
    {
        return new Matrix4f(modelView).mul(position).determinant() < 0F;
    }

    /** One draw with the culling of the model, as the live path does it. */
    static void runPlain(boolean culling, Runnable draw)
    {
        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        if (culling)
        {
            GlStateManager._enableCull();
        }
        else
        {
            GlStateManager._disableCull();
        }

        try
        {
            draw.run();
        }
        finally
        {
            if (cullWasEnabled)
            {
                GlStateManager._enableCull();
            }
            else
            {
                GlStateManager._disableCull();
            }
        }
    }

    static void run(SoftFaceMode mode, boolean flipWinding, Runnable draw)
    {
        cull(mode == SoftFaceMode.TWO_SIDED, true, mode == SoftFaceMode.TWO_SIDED, flipWinding, draw);
    }

    /** One pass of the faces: the ones that point away from the camera, or the ones that point toward it. */
    public static void single(boolean back, boolean flipWinding, Runnable draw)
    {
        cull(back, !back, true, flipWinding, draw);
    }

    /** Only the faces that point away from the camera: what a camera inside a piece sees of it. */
    static void runBack(boolean flipWinding, Runnable draw)
    {
        cull(true, false, true, flipWinding, draw);
    }

    private static void cull(boolean back, boolean front, boolean sorted, boolean flipWinding, Runnable draw)
    {
        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        int savedCullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
        int savedFrontFace = GL11.glGetInteger(GL11.GL_FRONT_FACE);
        boolean savedSorting = sorting;

        sorting = sorted;

        GlStateManager._enableCull();
        GL11.glFrontFace(flipWinding ? GL11.GL_CW : GL11.GL_CCW);

        try
        {
            if (back)
            {
                GL11.glCullFace(GL11.GL_FRONT);
                draw.run();
            }

            if (front)
            {
                GL11.glCullFace(GL11.GL_BACK);
                draw.run();
            }
        }
        finally
        {
            sorting = savedSorting;
            GL11.glCullFace(savedCullFace);
            GL11.glFrontFace(savedFrontFace);

            if (cullWasEnabled)
            {
                GlStateManager._enableCull();
            }
            else
            {
                GlStateManager._disableCull();
            }
        }
    }
}
