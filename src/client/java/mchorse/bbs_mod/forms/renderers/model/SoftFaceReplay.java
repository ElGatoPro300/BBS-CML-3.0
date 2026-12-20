package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.rendering.soft.SoftFaceMode;

import org.joml.Matrix4f;

import org.lwjgl.opengl.GL11;

/**
 * Replays a soft mesh draw with the faces the policy asks for. Back faces are
 * drawn before front faces so a translucent shell shows its interior in order;
 * the winding is flipped for mirrored transforms so GL's "back" stays the face
 * that points away from the camera.
 */
final class SoftFaceReplay
{
    private SoftFaceReplay()
    {}

    /** Whether the transform mirrors the model, which inverts the winding. */
    static boolean flipsWinding(Matrix4f modelView, Matrix4f position)
    {
        return new Matrix4f(modelView).mul(position).determinant() < 0F;
    }

    /** One draw with the culling of the model, as the live path does it. */
    static void runPlain(boolean culling, Runnable draw)
    {
        boolean cullWasEnabled = GlState.queryCullEnabled();

        if (culling)
        {
            GlState._enableCull();
        }
        else
        {
            GlState._disableCull();
        }

        try
        {
            draw.run();
        }
        finally
        {
            if (cullWasEnabled)
            {
                GlState._enableCull();
            }
            else
            {
                GlState._disableCull();
            }
        }
    }

    static void run(SoftFaceMode mode, boolean flipWinding, Runnable draw)
    {
        cull(mode == SoftFaceMode.TWO_SIDED, true, flipWinding, draw);
    }

    /** One pass of the faces: the ones that point away from the camera, or the ones that point toward it. */
    static void single(boolean back, boolean flipWinding, Runnable draw)
    {
        cull(back, !back, flipWinding, draw);
    }

    /** Only the faces that point away from the camera: what a camera inside a piece sees of it. */
    static void runBack(boolean flipWinding, Runnable draw)
    {
        cull(true, false, flipWinding, draw);
    }

    private static void cull(boolean back, boolean front, boolean flipWinding, Runnable draw)
    {
        if (!GlState.isOpenGl())
        {
            cullOverrides(back, front, flipWinding, draw);

            return;
        }

        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        int savedCullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
        int savedFrontFace = GL11.glGetInteger(GL11.GL_FRONT_FACE);

        GlState._enableCull();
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
            GL11.glCullFace(savedCullFace);
            GL11.glFrontFace(savedFrontFace);

            if (cullWasEnabled)
            {
                GlState._enableCull();
            }
            else
            {
                GlState._disableCull();
            }
        }
    }

    /**
     * The same passes on the backends that keep culling as overrides of {@link GlState}: there is no front-face winding
     * to set, so a mirrored transform swaps the face that is culled instead.
     */
    private static void cullOverrides(boolean back, boolean front, boolean flipWinding, Runnable draw)
    {
        boolean cullWasEnabled = GlState.isCullEnabled();
        int savedCullFace = GlState.getCullFace();

        GlState._enableCull();

        try
        {
            if (back)
            {
                GlState._cullFace(flipWinding ? GL11.GL_BACK : GL11.GL_FRONT);
                draw.run();
            }

            if (front)
            {
                GlState._cullFace(flipWinding ? GL11.GL_FRONT : GL11.GL_BACK);
                draw.run();
            }
        }
        finally
        {
            GlState._cullFace(savedCullFace);

            if (cullWasEnabled)
            {
                GlState._enableCull();
            }
            else
            {
                GlState._disableCull();
            }
        }
    }
}
