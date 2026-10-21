package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.rendering.soft.SoftFaceMode;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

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
        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        if (culling)
        {
            RenderSystem.enableCull();
        }
        else
        {
            RenderSystem.disableCull();
        }

        try
        {
            draw.run();
        }
        finally
        {
            if (cullWasEnabled)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }
        }
    }

    static void run(SoftFaceMode mode, boolean flipWinding, Runnable draw)
    {
        boolean cullWasEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        int savedCullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
        int savedFrontFace = GL11.glGetInteger(GL11.GL_FRONT_FACE);

        RenderSystem.enableCull();
        GL11.glFrontFace(flipWinding ? GL11.GL_CW : GL11.GL_CCW);

        try
        {
            if (mode == SoftFaceMode.TWO_SIDED)
            {
                GL11.glCullFace(GL11.GL_FRONT);
                draw.run();
            }

            GL11.glCullFace(GL11.GL_BACK);
            draw.run();
        }
        finally
        {
            GL11.glCullFace(savedCullFace);
            GL11.glFrontFace(savedFrontFace);

            if (cullWasEnabled)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }
        }
    }
}
