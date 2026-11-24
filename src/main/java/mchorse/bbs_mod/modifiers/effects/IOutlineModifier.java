package mchorse.bbs_mod.modifiers.effects;

/**
 * A modifier that says which limbs of a form are outlined and how. The walk gives it, in stack order, the table of the
 * form being drawn and the body-part prefix that leads from the owner of its stack to that form; the table merges the
 * contributions (see {@code OutlineTable}). Zero-UI.
 */
public interface IOutlineModifier
{
    /** Writes this modifier's contribution onto the table of the target. */
    void contributeOutline(OutlineTarget target, ModifierEnv env);
}
