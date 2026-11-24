package mchorse.bbs_mod.graphics;

import org.joml.Matrix3f;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * Compatibility facade for Minecraft 1.20.4 delegating to {@link RenderSystem}'s
 * inverse view rotation matrix, matching the 1.21+ {@code InverseView} API.
 */
public final class InverseView
{
    private InverseView()
    {}

    public static Matrix3f get()
    {
        return RenderSystem.getInverseViewRotationMatrix();
    }

    public static void set(Matrix3f value)
    {
        RenderSystem.setInverseViewRotationMatrix(value);
    }
}
