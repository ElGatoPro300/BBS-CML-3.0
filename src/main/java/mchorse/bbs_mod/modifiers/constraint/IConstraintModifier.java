package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;

/** A modifier that ties what it is on to something else. It only says what it wants: {@link ConstraintTable}. Zero-UI. */
public interface IConstraintModifier
{
    void contributeConstraint(ConstraintTable table, ModifierEnv env);
}
