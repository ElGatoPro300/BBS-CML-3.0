package mchorse.bbs_mod.camera;

import mchorse.bbs_mod.platform.ClipRay;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

public class CameraUtils
{
    public static Vector3f getMouseDirection(Matrix4f projection, Matrix4f view, int mx, int my, int vx, int vy, int vw, int vh)
    {
        mx -= vx;
        my -= vy;

        float w2 = vw / 2F;
        float h2 = vh / 2F;

        float x = (mx - w2) / w2;
        float y = (-my + h2) / h2;

        return getMouseDirection(projection, view, x, y);
    }

    /** Whether nothing gets smaller with the distance, so each point of the screen looks from its own place. */
    public static boolean isParallel(Matrix4fc projection)
    {
        return projection.m23() == 0F && projection.m33() == 1F;
    }

    public static Vector3f getMouseDirection(Matrix4f projection, Matrix4f view, float mx, float my)
    {
        if (isParallel(projection))
        {
            return getMouseRay(projection, view, mx, my, new Vector3f());
        }

        Matrix4f matrix4f = new Matrix4f(projection);

        matrix4f.mul(view);
        matrix4f.invert();

        Vector4f forward = new Vector4f(mx, my, 0, 1);

        matrix4f.transform(forward);

        return new Vector3f(forward.x, forward.y, forward.z);
    }

    public static Vector3f getMouseRay(Matrix4f projection, Matrix4f view, int mx, int my, int vx, int vy, int vw, int vh, Vector3f originOffset)
    {
        mx -= vx;
        my -= vy;

        float w2 = vw / 2F;
        float h2 = vh / 2F;

        return getMouseRay(projection, view, (mx - w2) / w2, (-my + h2) / h2, originOffset);
    }

    public static Vector3f getMouseRay(Matrix4f projection, Matrix4f view, float ndcX, float ndcY, Vector3f originOffset)
    {
        Matrix4f inverse = new Matrix4f(projection).mul(view).invert();
        Vector4f near = ClipRay.near(inverse, ndcX, ndcY);
        Vector4f far = ClipRay.far(inverse, ndcX, ndcY, near);

        near.div(near.w);

        Vector3f direction;

        /* A projection that has no end gives the direction itself */
        if (Math.abs(far.w) <= ClipRay.ENDLESS)
        {
            direction = new Vector3f(far.x, far.y, far.z).normalize();
        }
        else
        {
            far.div(far.w);
            direction = new Vector3f(far.x - near.x, far.y - near.y, far.z - near.z).normalize();
        }

        Vector4f forward = new Matrix4f(view).invert().transform(new Vector4f(0F, 0F, -1F, 0F));

        /* NDC depth order depends on the projection's depth convention (classic or reverse-Z),
         * but the ray must always point where the camera looks. */
        if (direction.dot(forward.x, forward.y, forward.z) < 0F)
        {
            direction.negate();
        }

        originOffset.set(near.x, near.y, near.z);
        originOffset.fma(-originOffset.dot(direction), direction);

        return direction;
    }
}
