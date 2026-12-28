package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;

/**
 * A modifier that changes the shape of what is drawn. The walk gives it, in stack order, the geometry table of the form being drawn (see
 * {@link GeometryTable}). It hands over what it wants to do with its parameters already read, and not the result: the walk runs before the pose of
 * the form is known. Zero-UI.
 *
 * <p>The table is registered when {@link GeometryTable} is first used, so a type that implements this has to name {@link GeometryTable#CAPABILITY}
 * where it is registered.</p>
 */
public interface IGeometryModifier
{
    /**
     * Writes the effect of this modifier onto the table of the target, on the pieces of the form it reaches
     * ({@link mchorse.bbs_mod.modifiers.runtime.PieceReach#of}). One with no strength writes nothing.
     */
    void contributeGeometry(GeometryTarget target, ModifierEnv env);
}
