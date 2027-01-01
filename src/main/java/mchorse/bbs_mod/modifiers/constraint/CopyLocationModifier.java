package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Puts something where its target is. */
public class CopyLocationModifier extends CopyModifier
{
    public static final Link ID = Link.bbs("copy_location");

    public final ValueFloat along = new ValueFloat(ALONG, 0F, 0F, 1F);

    public CopyLocationModifier()
    {
        this.add(this.along);
    }

    @Override
    protected float getAlong(ModifierEnv env)
    {
        return this.keyed(env, this.along);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    public CopyKind getKind()
    {
        return CopyKind.LOCATION;
    }
}
