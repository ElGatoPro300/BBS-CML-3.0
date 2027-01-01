package mchorse.bbs_mod.graphics;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * Compatibility facade for Minecraft 1.20.4 delegating to {@link RenderSystem}'s
 * inverse view rotation matrix, matching the 1.21+ {@code InverseView} API.
 */
public final class InverseView
{
    private InverseView()
    {}

    /**
     * The view of the world pass that is being drawn. Whether it is in the stack of the forms or in the model view of
     * the game depends on who draws them, so what is measured from the camera is placed with it.
     */
    private static final Matrix4f view = new Matrix4f();

    public static Matrix3f get()
    {
        return RenderSystem.getInverseViewRotationMatrix();
    }

    public static void set(Matrix3f value)
    {
        RenderSystem.setInverseViewRotationMatrix(value);
    }

    public static Matrix4f getView()
    {
        return view;
    }

    public static void setView(Matrix4f value)
    {
        view.set(value);
    }
}
