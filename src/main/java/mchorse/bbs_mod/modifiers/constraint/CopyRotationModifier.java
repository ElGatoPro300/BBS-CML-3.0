package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.resources.Link;

/** Turns something as its target is turned. */
public class CopyRotationModifier extends CopyModifier
{
    public static final Link ID = Link.bbs("copy_rotation");

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    public CopyKind getKind()
    {
        return CopyKind.ROTATION;
    }
}
