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

    /** The depth goes from 1 at the camera to 0 as far as it is seen. */
    public static Vector4f near(Matrix4f inverse, float x, float y)
    {
        return inverse.transform(new Vector4f(x, y, 1F, 1F));
    }

    /** With a depth of 0 to 1, what is at -1 is behind the eye (its {@code w} has the other sign): the end is at 0 then, and may have no distance ({@code w} of 0). */
    public static Vector4f far(Matrix4f inverse, float x, float y, Vector4f near)
    {
        Vector4f far = inverse.transform(new Vector4f(x, y, -1F, 1F));

        return far.w * near.w <= 0F ? inverse.transform(new Vector4f(x, y, 0F, 1F)) : far;
    }
}
