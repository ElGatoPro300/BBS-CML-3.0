package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.MathUtils;

/**
 * A bone that copies a part of what another one does: a number of the pose of the control, multiplied and kept between two limits, is added
 * to a number of the pose of the bone.
 *
 * @param shared whether the limits are for all that the bone copies to that number up to here, and not only for this
 */
public record BoneDriver(String control, DriverChannel from, DriverChannel to, float factor, float min, float max, boolean shared)
{
    public static final BoneDriver DEFAULT = new BoneDriver("", DriverChannel.MOVE_Y, DriverChannel.MOVE_Y, 1F, -1F, 1F, false);

    public static BoneDriver fromData(MapType data)
    {
        return new BoneDriver(
            data.getString("control"),
            DriverChannel.of(data.getString("from", DEFAULT.from.getId())),
            DriverChannel.of(data.getString("to", DEFAULT.to.getId())),
            data.getFloat("factor", DEFAULT.factor),
            data.getFloat("min", DEFAULT.min),
            data.getFloat("max", DEFAULT.max),
            data.getBool("shared", DEFAULT.shared)
        );
    }

    public MapType toData()
    {
        MapType data = new MapType();

        data.putString("control", this.control);
        data.putString("from", this.from.getId());
        data.putString("to", this.to.getId());
        data.putFloat("factor", this.factor);
        data.putFloat("min", this.min);
        data.putFloat("max", this.max);

        if (this.shared)
        {
            data.putBool("shared", true);
        }

        return data;
    }

    /** What the bone gets when the control has this. */
    public float getValue(float value)
    {
        return this.limit(value * this.factor);
    }

    public float limit(float value)
    {
        return MathUtils.clamp(value, Math.min(this.min, this.max), Math.max(this.min, this.max));
    }

    public BoneDriver withControl(String control)
    {
        return new BoneDriver(control, this.from, this.to, this.factor, this.min, this.max, this.shared);
    }

    public BoneDriver withFrom(DriverChannel from)
    {
        return new BoneDriver(this.control, from, this.to, this.factor, this.min, this.max, this.shared);
    }

    public BoneDriver withTo(DriverChannel to)
    {
        return new BoneDriver(this.control, this.from, to, this.factor, this.min, this.max, this.shared);
    }

    public BoneDriver withFactor(float factor)
    {
        return new BoneDriver(this.control, this.from, this.to, factor, this.min, this.max, this.shared);
    }

    public BoneDriver withLimits(float min, float max)
    {
        return new BoneDriver(this.control, this.from, this.to, this.factor, min, max, this.shared);
    }

    public BoneDriver withShared(boolean shared)
    {
        return new BoneDriver(this.control, this.from, this.to, this.factor, this.min, this.max, shared);
    }
}
