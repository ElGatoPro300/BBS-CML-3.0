package mchorse.bbs_mod.modifiers.registry;

import mchorse.bbs_mod.modifiers.array.ArrayModifierType;
import mchorse.bbs_mod.modifiers.bevel.BevelModifierType;
import mchorse.bbs_mod.modifiers.color.ColorAlphaModifierType;
import mchorse.bbs_mod.modifiers.color.ColorGlowModifierType;
import mchorse.bbs_mod.modifiers.color.ColorGradeModifierType;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifierType;
import mchorse.bbs_mod.modifiers.color.ColorPaintModifierType;
import mchorse.bbs_mod.modifiers.color.ColorTintModifierType;
import mchorse.bbs_mod.modifiers.constraint.CopyKind;
import mchorse.bbs_mod.modifiers.constraint.CopyLocationModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyModifierType;
import mchorse.bbs_mod.modifiers.constraint.CopyRotationModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyScaleModifier;
import mchorse.bbs_mod.modifiers.constraint.FollowPathModifierType;
import mchorse.bbs_mod.modifiers.constraint.LimitRotationModifierType;
import mchorse.bbs_mod.modifiers.constraint.LookAtModifierType;
import mchorse.bbs_mod.modifiers.constraint.SplineIkModifierType;
import mchorse.bbs_mod.modifiers.formula.MathModifierType;
import mchorse.bbs_mod.modifiers.formula.ReplaceModifierType;
import mchorse.bbs_mod.modifiers.glint.GlintModifierType;
import mchorse.bbs_mod.modifiers.material.MaterialModifierType;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesModifierType;
import mchorse.bbs_mod.modifiers.outline.OutlineModifierType;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifierType;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsModifierType;
import mchorse.bbs_mod.modifiers.overlay.OverlayPoseModifierType;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureModifierType;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformModifierType;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureModifierType;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsModifierType;
import mchorse.bbs_mod.modifiers.rope.FishingLineModifierType;
import mchorse.bbs_mod.modifiers.rope.LeashModifierType;
import mchorse.bbs_mod.modifiers.smear.SmearModifierType;
import mchorse.bbs_mod.modifiers.spring.SpringModifierType;
import mchorse.bbs_mod.modifiers.step.StepModifierType;
import mchorse.bbs_mod.modifiers.trail.TrailModifierType;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifierType;
import mchorse.bbs_mod.modifiers.types.sound.SoundModifierType;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifierType;
import mchorse.bbs_mod.modifiers.wind.WindModifierType;

/**
 * The modifier types that ship with the mod. Registering them in one place lets the contract check walk exactly
 * the types the game has, so a new built-in type is covered by adding it here and nowhere else.
 */
public final class BuiltInModifierTypes
{
    private BuiltInModifierTypes()
    {
    }

    public static void register(ModifierRegistry registry)
    {
        registry.register(new ShakeModifierType());
        registry.register(new VariablesModifierType());
        registry.register(new TrailModifierType());
        registry.register(new ArrayModifierType());
        /* Registered before the Visual outline so the picker lists it first */
        registry.register(new OutlineGeometryModifierType());
        registry.register(new OutlineModifierType());
        registry.register(new ColorGradeModifierType());
        registry.register(new ColorTintModifierType());
        registry.register(new ColorPaintModifierType());
        registry.register(new ColorGlowModifierType());
        registry.register(new ColorAlphaModifierType());
        registry.register(new ColorMaskModifierType());
        registry.register(new GlintModifierType());
        registry.register(new MaterialModifierType());
        registry.register(new StepModifierType());
        registry.register(new OverlayTransformModifierType());
        registry.register(new OverlayPoseModifierType());
        registry.register(new OverlayTextureModifierType());
        registry.register(new TransitionTextureModifierType());
        registry.register(new OverlayActionsModifierType());
        registry.register(new MathModifierType());
        registry.register(new ReplaceModifierType());
        registry.register(new SoundModifierType());
        registry.register(new LeashModifierType());
        registry.register(new FishingLineModifierType());
        registry.register(new ParticleEffectsModifierType());
        registry.register(new SmearModifierType());
        registry.register(new MotionLinesModifierType());
        registry.register(new SpringModifierType());
        registry.register(new WindModifierType());
        registry.register(new BevelModifierType());
        registry.register(new FollowPathModifierType());
        registry.register(new SplineIkModifierType());
        registry.register(new LookAtModifierType());
        registry.register(new CopyModifierType(CopyLocationModifier.ID, CopyKind.LOCATION, CopyLocationModifier::new));
        registry.register(new CopyModifierType(CopyRotationModifier.ID, CopyKind.ROTATION, CopyRotationModifier::new));
        registry.register(new CopyModifierType(CopyScaleModifier.ID, CopyKind.SCALE, CopyScaleModifier::new));
        registry.register(new LimitRotationModifierType());
    }
}
