package mchorse.bbs_mod.forms.path;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * How a path is seen: from its space to a rectangle of the screen, and back.
 *
 * @param matrix from the space of the path to the one of the projection
 */
public record PathView(Matrix4f matrix, float x, float y, float width, float height)
{
    private static final float NEAR = 1.0e-4F;

    private Vector4f transform(Vector3f place)
    {
        return this.matrix.transform(new Vector4f(place, 1F));
    }

    /** How far a place is for the perspective; what is not over 0 is behind the camera. */
    public float getDepth(Vector3f place)
    {
        return this.transform(place).w;
    }

    /** Where a place is on the screen, or null when it is behind the camera. */
    public Vector2f project(Vector3f place)
    {
        Vector4f seen = this.transform(place);

        if (seen.w < NEAR)
        {
            return null;
        }

        return new Vector2f(this.x + (seen.x / seen.w + 1F) / 2F * this.width, this.y + (1F - seen.y / seen.w) / 2F * this.height);
    }

    /** The place that is seen at a point of the screen and is as far as another one, or null when that one is behind the camera. */
    public Vector3f getPlace(float x, float y, Vector3f reference)
    {
        Vector4f seen = this.transform(reference);

        if (seen.w < NEAR)
        {
            return null;
        }

        /* What is as far has the same depth in the projection */
        seen.x = ((x - this.x) / this.width * 2F - 1F) * seen.w;
        seen.y = (1F - (y - this.y) / this.height * 2F) * seen.w;
        new Matrix4f(this.matrix).invert().transform(seen);

        Vector3f place = new Vector3f(seen.x, seen.y, seen.z).div(seen.w);

        return place.isFinite() ? place : null;
    }
}
