package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.utils.keyframes.texture.TextureCoordinates;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The positions of a map of a model taken to the space an origin is given in. */
final class SpaceCoordinates implements TextureCoordinates
{
    private final TextureCoordinates model;
    private final Matrix4f toSpace;
    private final Vector3f position = new Vector3f();

    SpaceCoordinates(TextureCoordinates model, Matrix4f toSpace)
    {
        this.model = model;
        this.toSpace = toSpace;
    }

    @Override
    public int width()
    {
        return this.model.width();
    }

    @Override
    public int height()
    {
        return this.model.height();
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
        return this.model.isMapped(pixelX, pixelY);
    }

    private Vector3f place(int pixelX, int pixelY)
    {
        return this.toSpace.transformPosition(this.model.u(pixelX, pixelY), this.model.v(pixelX, pixelY), this.model.z(pixelX, pixelY), this.position);
    }
}
