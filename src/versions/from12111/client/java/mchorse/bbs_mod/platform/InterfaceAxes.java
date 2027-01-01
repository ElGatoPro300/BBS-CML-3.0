package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/** The three axes of the world in the interface, which say where the camera looks. */
public final class InterfaceAxes
{
    private InterfaceAxes()
    {}

    public static void draw(Batcher2D batcher, int x, int y, float pitch, float yaw)
    {
        PoseStack stack = new PoseStack();

        stack.translate(x, y, 0F);
        stack.mulPose(Axis.XN.rotationDegrees(pitch));
        stack.mulPose(Axis.YP.rotationDegrees(yaw));
        stack.scale(-1F, -1F, -1F);
        Draw.coolerAxes(stack, 10F, 0.5F);
    }
}
