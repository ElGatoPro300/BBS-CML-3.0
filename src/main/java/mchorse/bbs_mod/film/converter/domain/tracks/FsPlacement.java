package mchorse.bbs_mod.film.converter.domain.tracks;

import mchorse.bbs_mod.data.types.MapType;

/**
 * Where a subtitle, an image or a video sits, in the units of 3.0. BBS FS measures in a frame 1080 units high, 3.0 in one 540 high,
 * so its offsets and scales are half of the ones of BBS FS.
 */
public record FsPlacement(double x, double y, double scaleX, double scaleY, double anchorX, double anchorY, double windowX, double windowY)
{
    public static final double RATIO = 0.5D;

    public static FsPlacement read(MapType placement, double defaultScale)
    {
        double scale = placement.getDouble("scale", placement.isEmpty() ? defaultScale : 1D);

        return new FsPlacement(
            placement.getDouble("offsetX") * RATIO,
            placement.getDouble("offsetY") * RATIO,
            placement.getDouble("scaleX", scale) * RATIO,
            placement.getDouble("scaleY", scale) * RATIO,
            placement.getDouble("anchorX", 0.5D),
            placement.getDouble("anchorY", 0.5D),
            placement.getDouble("windowX", 0.5D),
            placement.getDouble("windowY", 0.5D)
        );
    }

    public void write(MapType map)
    {
        map.putDouble("x", this.x);
        map.putDouble("y", this.y);
        map.putDouble("anchorX", this.anchorX);
        map.putDouble("anchorY", this.anchorY);
        map.putDouble("windowX", this.windowX);
        map.putDouble("windowY", this.windowY);
    }
}
