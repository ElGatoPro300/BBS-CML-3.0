package mchorse.bbs_mod.modifiers.constraint;

import java.util.List;

/** What is copied from the target. */
public enum CopyKind
{
    LOCATION("location", List.of(CopyMix.REPLACE, CopyMix.ADD)),
    ROTATION("rotation", List.of(CopyMix.REPLACE, CopyMix.ADD, CopyMix.BEFORE, CopyMix.AFTER)),
    SCALE("scale", List.of(CopyMix.REPLACE, CopyMix.MULTIPLY));

    public final String id;
    /** How it can be mixed with its own. */
    public final List<CopyMix> mixes;

    CopyKind(String id, List<CopyMix> mixes)
    {
        this.id = id;
        this.mixes = mixes;
    }

    /** What is not known, or is of another kind, replaces. */
    public CopyMix getMix(String id)
    {
        for (CopyMix mix : this.mixes)
        {
            if (mix.id.equals(id))
            {
                return mix;
            }
        }

        return CopyMix.REPLACE;
    }
}
