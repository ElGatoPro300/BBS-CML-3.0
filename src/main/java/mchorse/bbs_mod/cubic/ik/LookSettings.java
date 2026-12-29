package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.data.types.MapType;

/**
 * How a bone looks at its target: a flat eye slides over the face, up to its limits on each side, and one with volume turns.
 *
 * @param slide  whether it slides instead of turning
 * @param travel how far it slides for a target that is right at its side, in pixels
 * @param minX   the limits of the slide, in the numbers the pose of the bone has
 * @param angle  how far it can turn, in degrees
 */
public record LookSettings(boolean slide, float travel, float minX, float maxX, float minY, float maxY, float angle)
{
    public static final LookSettings DEFAULT = new LookSettings(true, 3F, -1F, 1F, -1F, 1F, 45F);

    public static LookSettings fromData(MapType data)
    {
        return new LookSettings(
            data.getBool("slide", DEFAULT.slide),
            data.getFloat("travel", DEFAULT.travel),
            data.getFloat("min_x", DEFAULT.minX),
            data.getFloat("max_x", DEFAULT.maxX),
            data.getFloat("min_y", DEFAULT.minY),
            data.getFloat("max_y", DEFAULT.maxY),
            data.getFloat("angle", DEFAULT.angle)
        );
    }

    public MapType toData()
    {
        MapType data = new MapType();

        data.putBool("slide", this.slide);
        data.putFloat("travel", this.travel);
        data.putFloat("min_x", this.minX);
        data.putFloat("max_x", this.maxX);
        data.putFloat("min_y", this.minY);
        data.putFloat("max_y", this.maxY);
        data.putFloat("angle", this.angle);

        return data;
    }

    public LookSettings withSlide(boolean slide)
    {
        return new LookSettings(slide, this.travel, this.minX, this.maxX, this.minY, this.maxY, this.angle);
    }

    public LookSettings withTravel(float travel)
    {
        return new LookSettings(this.slide, travel, this.minX, this.maxX, this.minY, this.maxY, this.angle);
    }

    public LookSettings withSides(float minX, float maxX)
    {
        return new LookSettings(this.slide, this.travel, minX, maxX, this.minY, this.maxY, this.angle);
    }

    public LookSettings withHeights(float minY, float maxY)
    {
        return new LookSettings(this.slide, this.travel, this.minX, this.maxX, minY, maxY, this.angle);
    }

    public LookSettings withAngle(float angle)
    {
        return new LookSettings(this.slide, this.travel, this.minX, this.maxX, this.minY, this.maxY, angle);
    }
}
