package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.platform.ProjectionKind;

import net.minecraft.resources.Identifier;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * What the next draw takes besides its program: its textures, its color, its lights and its projection.
 *
 * <p>Since 1.21.5 the game has none of it outside of its render passes: the textures are the ones bound in their units, and the rest is
 * kept by {@link ShaderDrawScope}, which writes it for the program when it draws.</p>
 */
public final class DrawLook
{
    private static final Vector3f[] NO_LIGHTS = {new Vector3f(0.2F, 1F, -0.7F).normalize(), new Vector3f(-0.2F, 1F, 0.7F).normalize()};

    private static float glintAlpha = 1F;
    private static float lineWidth = 1F;
    private static Matrix4f savedProjection;
    private static ProjectionKind savedKind;

    private DrawLook()
    {}

    public static void setTexture(int unit, int texture)
    {
        ShaderDrawScope.setShaderTexture(unit, texture);
    }

    public static void setTexture(int unit, Identifier texture)
    {
        ShaderDrawScope.setShaderTexture(unit, texture);
    }

    public static int getTexture(int unit)
    {
        return ShaderDrawScope.getShaderTexture(unit);
    }

    public static void setColor(float red, float green, float blue, float alpha)
    {
        ShaderDrawScope.setColor(red, green, blue, alpha);
    }

    public static float[] getColor()
    {
        return ShaderDrawScope.getColorArray();
    }

    public static void setGlintAlpha(float alpha)
    {
        glintAlpha = alpha;
    }

    public static float getGlintAlpha()
    {
        return glintAlpha;
    }

    public static void setTextureMatrix(Matrix4f matrix)
    {
        ShaderDrawScope.setTextureMatrix(matrix);
    }

    public static void resetTextureMatrix()
    {
        ShaderDrawScope.resetTextureMatrix();
    }

    public static void setLights(Vector3f first, Vector3f second)
    {
        FormLighting.get().set(first, second);
    }

    /** The two directions of the light there is now; the ones of the day when nobody knows them. */
    public static Vector3f[] getLights()
    {
        Vector3f[] lights = LightDirections.get(RenderSystem.getShaderLights());

        return lights == null ? new Vector3f[] {new Vector3f(NO_LIGHTS[0]), new Vector3f(NO_LIGHTS[1])} : lights;
    }

    public static void setLineWidth(float width)
    {
        lineWidth = width;
    }

    public static float getLineWidth()
    {
        return lineWidth;
    }

    public static Matrix4f getProjection()
    {
        return ShaderDrawScope.readProjection();
    }

    public static void saveProjection()
    {
        savedProjection = ShaderDrawScope.readProjection();
        savedKind = ProjectionKind.exact();
    }

    public static void restoreProjection()
    {
        if (savedProjection != null)
        {
            savedKind.set(savedProjection);
        }

        savedProjection = null;
    }
}
