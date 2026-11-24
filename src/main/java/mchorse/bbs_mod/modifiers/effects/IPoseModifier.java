package mchorse.bbs_mod.modifiers.effects;

/**
 * Capability of a modifier that moves forms, body parts or bones. The pose
 * walk runs it, in stack order, for every target it evaluates; the modifier
 * decides whether and how much it applies (its scope, limbs, envelope and
 * enabled switch are its own business).
 */
public interface IPoseModifier
{
    /** Writes this modifier's contribution onto the target. */
    void applyPose(PoseTarget target, ModifierEnv env);
}
