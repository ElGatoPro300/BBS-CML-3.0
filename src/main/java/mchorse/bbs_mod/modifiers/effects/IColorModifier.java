package mchorse.bbs_mod.modifiers.effects;

/**
 * A modifier that colours a form, or says where another one does. The walk gives it, in stack order, the table of the
 * form being drawn and the body-part prefix that leads from the owner of its stack to that form; the table links the
 * effects with the masks that point at them (see {@code ColorTable}). Zero-UI.
 */
public interface IColorModifier
{
    /** Writes this modifier's contribution onto the table of the target. */
    void contributeColor(ColorTarget target, ModifierEnv env);
}
