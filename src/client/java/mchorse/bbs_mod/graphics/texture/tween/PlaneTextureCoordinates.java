package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.utils.keyframes.texture.FlatShape;
import mchorse.bbs_mod.utils.keyframes.texture.TextureCoordinates;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Where each texel of the image of a flat form stands: on its quad, taken to the space an origin is given in. A texel the crop
 * leaves out is given the place it would have if the quad went on.
 */
final class PlaneTextureCoordinates implements TextureCoordinates
{
    private final FlatShape shape;
    private final Matrix4f toSpace;
    private final int width;
    private final int height;
    private final Matrix4f toQuad;
    private final Vector3f position = new Vector3f();

    PlaneTextureCoordinates(FlatShape shape, Matrix4f toSpace, int width, int height)
    {
        this.shape = shape;
        this.toSpace = toSpace;
        this.width = width;
        this.height = height;
        this.toQuad = slide(shape).invert();
    }

    /** What the offset and the rotation of a flat form do to the part of the image its quad shows. */
    private static Matrix4f slide(FlatShape shape)
    {
        float x = (shape.left() + shape.right()) / 2F;
        float y = (shape.top() + shape.bottom()) / 2F;

        return new Matrix4f()
            .translate(x, y, 0F)
            .rotateZ((float) Math.toRadians(shape.rotation()))
            .translate(shape.offsetU(), shape.offsetV(), 0F)
            .translate(-x, -y, 0F);
    }

    /** The position on the quad of a point of the image given as the quad shows it with no offset nor rotation. */
    static Vector3f onQuad(FlatShape shape, float u, float v, Vector3f into)
    {
        if (shape.resize())
        {
            u = (u - shape.left()) / Math.max(1.0E-5F, shape.right() - shape.left());
            v = (v - shape.top()) / Math.max(1.0E-5F, shape.bottom() - shape.top());
        }

        return into.set((u - 0.5F) * shape.halfWidth(), -(v - 0.5F) * shape.halfHeight(), 0F);
    }

    @Override
    public int width()
    {
        return this.width;
    }

    @Override
    public int height()
    {
        return this.height;
    }

    @Override
    public float u(int pixelX, int pixelY)
    {
        return this.place(pixelX, pixelY).x;
    }

    @Override
    public float v(int pixelX, int pixelY)
    {
        return this.place(pixelX, pixelY).y;
    }

    @Override
    public float z(int pixelX, int pixelY)
    {
        return this.place(pixelX, pixelY).z;
    }

    @Override
    public boolean isMapped(int pixelX, int pixelY)
    {
        return true;
    }

    private Vector3f place(int pixelX, int pixelY)
    {
        this.toQuad.transformPosition((pixelX + 0.5F) / this.width, (pixelY + 0.5F) / this.height, 0F, this.position);
        onQuad(this.shape, this.position.x, this.position.y, this.position);

        return this.toSpace.transformPosition(this.position);
    }
}
