package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.utils.keyframes.texture.TextureCoordinates;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;

/** The positions of a map of a model taken to the space an origin is given in. */
final class SpaceCoordinates implements TextureCoordinates
{
    private final TextureCoordinates model;
    private final Matrix4f toSpace;
    private final ModelTextureCoordinateMap posed;
    /* By bone of the map, the move of its pose taken to the space; a bone with none goes with the plain one */
    private final Matrix4f[] ofBone;
    private final Vector3f position = new Vector3f();
    private final Vector3f blended = new Vector3f();

    SpaceCoordinates(TextureCoordinates model, Matrix4f toSpace)
    {
        this(model, toSpace, null);
    }

    /** @param bones by bone, what takes a position of the model at rest to where its pose has it, or {@code null} for the rest */
    SpaceCoordinates(TextureCoordinates model, Matrix4f toSpace, Map<String, Matrix4f> bones)
    {
        this.model = model;
        this.toSpace = toSpace;

        if (bones != null && model instanceof ModelTextureCoordinateMap map)
        {
            List<String> names = map.bones();

            this.posed = map;
            this.ofBone = new Matrix4f[names.size()];

            for (int i = 0; i < names.size(); i++)
            {
                Matrix4f move = bones.get(names.get(i));

                this.ofBone[i] = move == null ? toSpace : new Matrix4f(toSpace).mul(move);
            }
        }
        else
        {
            this.posed = null;
            this.ofBone = null;
        }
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
        float x = this.model.u(pixelX, pixelY);
        float y = this.model.v(pixelX, pixelY);
        float z = this.model.z(pixelX, pixelY);

        if (this.posed == null)
        {
            return this.toSpace.transformPosition(x, y, z, this.position);
        }

        /* Each bone that moves the texel takes it where its pose has it, and they are mixed by what each takes of it */
        float used = 0F;
        float rx = 0F;
        float ry = 0F;
        float rz = 0F;

        for (int slot = 0; slot < this.posed.slots(); slot++)
        {
            int bone = this.posed.boneAt(pixelX, pixelY, slot);

            if (bone < 0)
            {
                continue;
            }

            float weight = this.posed.weightAt(pixelX, pixelY, slot);

            this.ofBone[bone].transformPosition(x, y, z, this.blended);
            rx += this.blended.x * weight;
            ry += this.blended.y * weight;
            rz += this.blended.z * weight;
            used += weight;
        }

        if (used < 0.9999F)
        {
            this.toSpace.transformPosition(x, y, z, this.blended);
            rx += this.blended.x * (1F - used);
            ry += this.blended.y * (1F - used);
            rz += this.blended.z * (1F - used);
        }

        return this.position.set(rx, ry, rz);
    }
}
