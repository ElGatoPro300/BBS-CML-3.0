package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.utils.AABB;

import org.joml.Vector3f;

/** The box the blocks of a {@link HolePicture} are in, on the body with its joint straight. It is read and never changed. Zero-UI. */
public record HoleBox(Vector3f min, Vector3f size)
{
    static HoleBox around(Vector3f[] places)
    {
        if (places == null || places.length == 0)
        {
            return new HoleBox(new Vector3f(), new Vector3f());
        }

        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);

        for (Vector3f place : places)
        {
            min.min(place);
            max.max(place);
        }

        return new HoleBox(min, max.sub(min));
    }

    /** @param margin how much further than the box it goes on each side */
    static HoleBox of(AABB box, float margin)
    {
        return new HoleBox(
            new Vector3f((float) box.x, (float) box.y, (float) box.z).sub(margin, margin, margin),
            new Vector3f((float) box.w, (float) box.h, (float) box.d).add(margin * 2F, margin * 2F, margin * 2F)
        );
    }

    /** @return the place of a part of the box, 0 to 1 along each axis */
    Vector3f at(float x, float y, float z, Vector3f dest)
    {
        return dest.set(x, y, z).mul(this.size).add(this.min);
    }

    boolean has(float x, float y, float z)
    {
        return x >= this.min.x && y >= this.min.y && z >= this.min.z && x <= this.min.x + this.size.x && y <= this.min.y + this.size.y && z <= this.min.z + this.size.z;
    }

    /** @return which part of the box a place is, along an axis: 0 to 1, also for one out of it */
    float partOf(Vector3f place, int axis)
    {
        float length = this.size.get(axis);

        return length > 0F ? Math.max(0F, Math.min(1F, (place.get(axis) - this.min.get(axis)) / length)) : 0F;
    }
}
