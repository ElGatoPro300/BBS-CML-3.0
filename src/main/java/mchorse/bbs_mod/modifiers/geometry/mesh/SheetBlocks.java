package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Vector3f;

/** The blocks of a {@link GeometrySheet}, as a grid of their own. Zero-UI. */
final class SheetBlocks
{
    private final GeometrySheet sheet;
    private final String bone;
    private final float[] xs;
    private final float[] ys;
    private final boolean behind;
    private final GeometryBlock[] known;

    SheetBlocks(GeometrySheet sheet, String bone, float[] xs, float[] ys, boolean behind)
    {
        this.sheet = sheet;
        this.bone = bone;
        this.xs = xs;
        this.ys = ys;
        this.behind = behind;
        this.known = new GeometryBlock[(xs.length - 1) * (ys.length - 1)];
    }

    GeometryBlock get(int i)
    {
        if (this.known[i] == null)
        {
            int columns = this.xs.length - 1;
            int row = i / columns;
            int column = i % columns;
            Vector3f centre = new Vector3f();
            Vector3f normal = new Vector3f();

            this.sheet.at(GeometrySheet.mix(this.xs[column], this.xs[column + 1], 0.5F), GeometrySheet.mix(this.ys[row], this.ys[row + 1], 0.5F), centre, normal);
            this.known[i] = new GeometryBlock(this.bone, 0, 0, row, column, centre, normal.mul(this.behind ? -1F : 1F));
        }

        return this.known[i];
    }

    float[] xs()
    {
        return this.xs;
    }

    float[] ys()
    {
        return this.ys;
    }

    int count()
    {
        return this.known.length;
    }

    /** @return the one a place of the plane is in */
    GeometryBlock at(float x, float y)
    {
        return this.get(GeometrySheet.cell(this.ys, y) * (this.xs.length - 1) + GeometrySheet.cell(this.xs, x));
    }
}
