package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.rendering.soft.SoftFaceMode;

import org.joml.Matrix4f;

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
        boolean cullWasEnabled = GlState.isCullEnabled();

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
        cullOverrides(back, front, flipWinding, draw);
    }

    /**
     * Culling is an override of {@link GlState}: there is no front-face winding
     * to set, so a mirrored transform swaps the face that is culled instead.
     */
    private static void cullOverrides(boolean back, boolean front, boolean flipWinding, Runnable draw)
    {
        boolean cullWasEnabled = GlState.isCullEnabled();
        boolean savedCullFace = GlState.isFrontFaceCulled();

        GlState._enableCull();

        try
        {
            if (back)
            {
                GlState.setFrontFaceCulled(!flipWinding);
                draw.run();
            }

            if (front)
            {
                GlState.setFrontFaceCulled(flipWinding);
                draw.run();
            }
        }
        finally
        {
            GlState.setFrontFaceCulled(savedCullFace);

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
