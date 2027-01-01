package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;

/** The three axes of the world in the interface, which say where the camera looks. */
public final class InterfaceAxes
{
    private InterfaceAxes()
    {}

    public static void draw(Batcher2D batcher, int x, int y, float pitch, float yaw)
    {
        ModelViews.push();
        ModelViews.mul(new Matrix4f(GuiMatrices.matrix(batcher.getContext()))
            .translate(x, y, 0F)
            .rotate(Axis.XN.rotationDegrees(pitch))
            .rotate(Axis.YP.rotationDegrees(yaw))
            .scale(-1F, -1F, -1F));
        ModelViews.apply();
        RenderSystem.renderCrosshair(10);
        ModelViews.pop();
        ModelViews.apply();
    }
}
