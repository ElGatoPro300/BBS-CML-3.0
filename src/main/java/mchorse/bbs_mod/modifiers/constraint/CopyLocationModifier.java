package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.resources.Link;

/** Puts something where its target is. */
public class CopyLocationModifier extends CopyModifier
{
    public static final Link ID = Link.bbs("copy_location");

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
