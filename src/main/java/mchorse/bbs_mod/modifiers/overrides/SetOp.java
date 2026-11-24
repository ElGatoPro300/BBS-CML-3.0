package mchorse.bbs_mod.modifiers.overrides;

import java.util.Locale;

/**
 * What a rule does to a set (the bones a Limbs modifier affects). The operand
 * is the rule's set; the base is the membership produced so far (the form
 * default, the keyed weights, earlier rules).
 */
public enum SetOp
{
    /** Only the bones of the operand are in. */
    SET,
    /** The bones of the operand are in too. */
    ADD,
    /** The bones of the operand are out. */
    REMOVE;

    public String id()
    {
        return this.name().toLowerCase(Locale.ROOT);
    }

    public static SetOp fromId(String id)
    {
        for (SetOp op : values())
        {
            if (op.id().equals(id))
            {
                return op;
            }
        }

        return SET;
    }

    public SetOp next()
    {
        SetOp[] all = values();

        return all[(this.ordinal() + 1) % all.length];
    }
}
