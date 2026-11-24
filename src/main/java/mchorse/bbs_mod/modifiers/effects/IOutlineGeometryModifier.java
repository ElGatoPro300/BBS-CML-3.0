package mchorse.bbs_mod.modifiers.effects;

/**
 * A modifier that says which limbs of a form get a geometry outline and how. The walk gives it, in stack order, the table of
 * the form being drawn and the body-part prefix that leads from the owner of its stack to that form; the table keeps every
 * contribution and nests them (see {@code OutlineGeometryTable}). Zero-UI.
 */
public interface IOutlineGeometryModifier
{
    /** Writes this modifier's contribution onto the table of the target. */
    void contributeOutlineGeometry(OutlineGeometryTarget target, ModifierEnv env);
}
