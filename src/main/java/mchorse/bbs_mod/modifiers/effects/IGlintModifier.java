package mchorse.bbs_mod.modifiers.effects;

/**
 * A modifier that draws an enchantment glint on a form or on some of its limbs. The walk gives it, in stack order, the
 * table of the form being drawn and the body-part prefix that leads from the owner of its stack to that form; the table
 * keeps every contribution as a layer (see {@code GlintTable}). Zero-UI.
 */
public interface IGlintModifier
{
    /** Writes this modifier's contribution onto the table of the target. */
    void contributeGlint(GlintTarget target, ModifierEnv env);
}
