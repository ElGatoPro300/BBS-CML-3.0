package mchorse.bbs_mod.platform;

import org.joml.Matrix4f;
import org.joml.Vector4f;

/** The two ends of what is seen through a point of the screen, before they are divided by their {@code w}. */
public final class ClipRay
{
    /** Under this, the {@code w} of an end says that it has no distance. */
    public static final float ENDLESS = 1.0E-7F;

    private ClipRay()
    {}

    public static Vector4f near(Matrix4f inverse, float x, float y)
    {
        return inverse.transform(new Vector4f(x, y, -1F, 1F));
    }

    public static Vector4f far(Matrix4f inverse, float x, float y, Vector4f near)
    {
        return inverse.transform(new Vector4f(x, y, 1F, 1F));
    }
}
