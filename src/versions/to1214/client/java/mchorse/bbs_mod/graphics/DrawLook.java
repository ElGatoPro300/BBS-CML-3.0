package mchorse.bbs_mod.graphics;

import net.minecraft.resources.Identifier;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

/** What the game gives to the program of each draw: its textures, its color, its lights, its projection. */
public final class DrawLook
{
    private DrawLook()
    {}

    public static void setTexture(int unit, int texture)
    {
        RenderSystem.setShaderTexture(unit, texture);
    }

    public static void setTexture(int unit, Identifier texture)
    {
        RenderSystem.setShaderTexture(unit, texture);
    }

    public static int getTexture(int unit)
    {
        return RenderSystem.getShaderTexture(unit);
    }

    public static void setColor(float red, float green, float blue, float alpha)
    {
        RenderSystem.setShaderColor(red, green, blue, alpha);
    }

    /** @return the color itself: copy it to keep it */
    public static float[] getColor()
    {
        return RenderSystem.getShaderColor();
    }

    public static void setGlintAlpha(float alpha)
    {
        RenderSystem.setShaderGlintAlpha(alpha);
    }

    public static float getGlintAlpha()
    {
        return RenderSystem.getShaderGlintAlpha();
    }

    public static void setTextureMatrix(Matrix4f matrix)
    {
        RenderSystem.setTextureMatrix(matrix);
    }

    public static void resetTextureMatrix()
    {
        RenderSystem.resetTextureMatrix();
    }

    public static void setLights(Vector3f first, Vector3f second)
    {
        RenderSystem.setShaderLights(first, second);
    }

    /** @return the directions of the two lights, which are not copies */
    public static Vector3f[] getLights()
    {
        return RenderSystem.shaderLightDirections;
    }

    public static void setLineWidth(float width)
    {
        RenderSystem.lineWidth(width);
    }

    public static float getLineWidth()
    {
        return RenderSystem.getShaderLineWidth();
    }

    public static Matrix4f getProjection()
    {
        return RenderSystem.getProjectionMatrix();
    }

    /** Keeps the projection until {@link #restoreProjection()}. Only one can be kept. */
    public static void saveProjection()
    {
        RenderSystem.backupProjectionMatrix();
    }

    public static void restoreProjection()
    {
        RenderSystem.restoreProjectionMatrix();
    }
}
