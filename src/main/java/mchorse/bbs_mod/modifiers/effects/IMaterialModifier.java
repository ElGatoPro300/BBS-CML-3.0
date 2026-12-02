package mchorse.bbs_mod.modifiers.effects;

/**
 * Capability implemented by modifiers that contribute synthetic LabPBR channel overrides
 * (smoothness, metallic, SSS, emission, relief) to a form's materials or limbs.
 */
public interface IMaterialModifier
{
    public void contributeMaterial(MaterialTarget target, ModifierEnv env);
}
