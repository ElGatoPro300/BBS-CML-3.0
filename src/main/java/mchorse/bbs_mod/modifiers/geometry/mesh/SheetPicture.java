package mchorse.bbs_mod.modifiers.geometry.mesh;

/**
 * The holes of something flat, told apart from it: whoever draws it leaves out the pixels. Zero-UI.
 *
 * @param picture one tile for all the plane
 * @param x       where the plane starts, and how long it is
 */
public record SheetPicture(HolePicture picture, HoleOrder order, float x, float y, float width, float height)
{
    /** @return where a place of the plane is on the picture ({@link HolePicture#spot}) */
    public int spot(float x, float y)
    {
        return this.picture.spot(0, (x - this.x) / this.width, (y - this.y) / this.height);
    }

    /** How many of the blocks are gone in this draw. */
    public HoleAmounts amounts()
    {
        return this.order.amounts(this.picture.box());
    }
}
