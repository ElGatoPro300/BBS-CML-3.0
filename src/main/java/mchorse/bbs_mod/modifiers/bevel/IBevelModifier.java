package mchorse.bbs_mod.modifiers.bevel;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;

/** A modifier that rounds the edges of what is drawn. The walk gives it the table of the form ({@link BevelTable}) in stack order. Zero-UI. */
public interface IBevelModifier
{
    /** @param prefix the body-part chain from the owner of the stack to the form ({@code ""} when the stack is the form's own) */
    void contributeBevel(BevelTable table, String prefix, ModifierEnv env);
}
