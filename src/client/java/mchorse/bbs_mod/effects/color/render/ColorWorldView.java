package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.platform.Cameras;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4d;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * Where the view space of the draw that is running stands in the world, for the masks in the WORLD space: the world
 * position of a point of the view is the position of the camera plus the point turned back by the view. It is built
 * in double precision, so the coordinates of the world (thousands of blocks) never reach the shader: the matrix the
 * shader gets takes a view position straight to the space of the mask, where the numbers are small. The shader needs
 * no world position of its own, which is why this also works with a shader pack.
 */
public final class ColorWorldView
{
    private ColorWorldView()
    {}

    /**
     * @return the transform from the view space of the current draw to the world, or {@code null} when the view cannot
     *         be inverted. Outside the world render (a preview, a framebuffer) the origin of the view counts as the
     *         origin of the world.
     */
    public static Matrix4d current()
    {
        Matrix4d view = new Matrix4d(RenderSystem.getModelViewMatrix());

        if (!view.isFinite() || Math.abs(view.determinant()) <= 1E-12D)
        {
            return null;
        }

        Matrix4d world = new Matrix4d();

        if (BBSRendering.isRenderingWorld() && !BBSRendering.isRenderingOffscreen())
        {
            Vec3 position = Cameras.position(Minecraft.getInstance().gameRenderer.getMainCamera());

            world.translate(position.x, position.y, position.z);
        }

        return world.mul(view.invert());
    }
}
