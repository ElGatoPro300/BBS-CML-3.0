package mchorse.bbs_mod.modifiers.constraint;

/** Some of the three axes. */
public record CopyAxes(boolean x, boolean y, boolean z)
{
    public boolean has(int axis)
    {
        return axis == 0 ? this.x : axis == 1 ? this.y : this.z;
    }

    public boolean hasAll()
    {
        return this.x && this.y && this.z;
    }

    public boolean hasAny()
    {
        return this.x || this.y || this.z;
    }
}
