package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;

/** Makes something as big as its target. */
public class CopyScaleModifier extends CopyModifier
{
    public static final Link ID = Link.bbs("copy_scale");

    /** One size for the three axes, with the same volume. */
    public final ValueBoolean even = new ValueBoolean("even", false);

    public CopyScaleModifier()
    {
        this.add(this.even);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    public CopyKind getKind()
    {
        return CopyKind.SCALE;
    }

    @Override
    protected boolean isEven()
    {
        return this.even.get();
    }
}
