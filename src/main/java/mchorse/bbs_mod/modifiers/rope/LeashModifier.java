package mchorse.bbs_mod.modifiers.rope;

import mchorse.bbs_mod.resources.Link;

/** The lead of the game: a ribbon with its two browns, from whoever holds it to the leashed one. */
public class LeashModifier extends RopeModifier
{
    public static final Link ID = Link.bbs("leash");

    public LeashModifier()
    {
        super(RopeCurve.LEASH, RopeStyle.RIBBON, new float[] {0.5F, 0.4F, 0.3F}, new float[] {0.35F, 0.28F, 0.21F});
    }

    @Override
    public Link getType()
    {
        return ID;
    }
}
