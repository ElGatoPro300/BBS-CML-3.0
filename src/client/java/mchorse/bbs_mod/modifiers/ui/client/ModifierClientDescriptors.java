package mchorse.bbs_mod.modifiers.ui.client;

import mchorse.bbs_mod.modifiers.color.ColorAlphaModifier;
import mchorse.bbs_mod.modifiers.color.ColorAlphaModifierType;
import mchorse.bbs_mod.modifiers.color.ColorGlowModifier;
import mchorse.bbs_mod.modifiers.color.ColorGlowModifierType;
import mchorse.bbs_mod.modifiers.color.ColorGradeModifier;
import mchorse.bbs_mod.modifiers.color.ColorGradeModifierType;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifier;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifierType;
import mchorse.bbs_mod.modifiers.color.ColorPaintModifier;
import mchorse.bbs_mod.modifiers.color.ColorPaintModifierType;
import mchorse.bbs_mod.modifiers.color.ColorTintModifier;
import mchorse.bbs_mod.modifiers.color.ColorTintModifierType;
import mchorse.bbs_mod.modifiers.constraint.CopyKind;
import mchorse.bbs_mod.modifiers.constraint.CopyLocationModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyRotationModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyScaleModifier;
import mchorse.bbs_mod.modifiers.formula.MathModifierType;
import mchorse.bbs_mod.modifiers.formula.ReplaceModifierType;
import mchorse.bbs_mod.modifiers.rope.FishingLineModifier;
import mchorse.bbs_mod.modifiers.rope.LeashModifier;
import mchorse.bbs_mod.modifiers.types.array.ArrayModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.bevel.BevelModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.color.ColorModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.color.UIColorAlphaModifierPanel;
import mchorse.bbs_mod.modifiers.types.color.UIColorGlowModifierPanel;
import mchorse.bbs_mod.modifiers.types.color.UIColorGradeModifierPanel;
import mchorse.bbs_mod.modifiers.types.color.UIColorMaskModifierPanel;
import mchorse.bbs_mod.modifiers.types.color.UIColorPaintModifierPanel;
import mchorse.bbs_mod.modifiers.types.color.UIColorTintModifierPanel;
import mchorse.bbs_mod.modifiers.types.constraint.CopyModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.constraint.FollowPathModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.constraint.LimitRotationModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.constraint.LookAtModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.constraint.SplineIkModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.formula.FormulaModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.glint.GlintModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.material.MaterialModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.motionlines.MotionLinesModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.outline.OutlineModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.outlinegeometry.OutlineGeometryModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.overlay.OverlayActionsModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.overlay.OverlayPoseModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.overlay.OverlayTextureModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.overlay.OverlayTransformModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.overlay.TransitionTextureModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.particleeffects.ParticleEffectsModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.rope.RopeModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.smear.SmearModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.sound.SoundModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.spring.SpringModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.step.StepModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.trail.TrailModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.wind.WindModifierClientDescriptor;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Client registry of modifier presentation descriptors.
 */
public final class ModifierClientDescriptors
{
    public static final ModifierClientDescriptors INSTANCE = new ModifierClientDescriptors();

    private final Map<Link, IModifierClientDescriptor> descriptors = new LinkedHashMap<>();

    static
    {
        INSTANCE.register(new ShakeModifierClientDescriptor());
        INSTANCE.register(new RopeModifierClientDescriptor(LeashModifier.ID, Icons.LINK, 0x8a6a45));
        INSTANCE.register(new RopeModifierClientDescriptor(FishingLineModifier.ID, Icons.CURVES, 0x4a7f95));
        INSTANCE.register(new ParticleEffectsModifierClientDescriptor());
        INSTANCE.register(new SmearModifierClientDescriptor());
        INSTANCE.register(new MotionLinesModifierClientDescriptor());
        INSTANCE.register(new SpringModifierClientDescriptor());
        INSTANCE.register(new WindModifierClientDescriptor());
        INSTANCE.register(new BevelModifierClientDescriptor());
        INSTANCE.register(new FollowPathModifierClientDescriptor());
        INSTANCE.register(new SplineIkModifierClientDescriptor());
        INSTANCE.register(new LookAtModifierClientDescriptor());
        INSTANCE.register(new CopyModifierClientDescriptor(CopyLocationModifier.ID, CopyKind.LOCATION, Icons.ALL_DIRECTIONS));
        INSTANCE.register(new CopyModifierClientDescriptor(CopyRotationModifier.ID, CopyKind.ROTATION, Icons.REFRESH));
        INSTANCE.register(new CopyModifierClientDescriptor(CopyScaleModifier.ID, CopyKind.SCALE, Icons.SCALE));
        INSTANCE.register(new LimitRotationModifierClientDescriptor());
        INSTANCE.register(new FormulaModifierClientDescriptor(MathModifierType.ID, Icons.GRAPH, 0x6820ad));
        INSTANCE.register(new FormulaModifierClientDescriptor(ReplaceModifierType.ID, Icons.REFRESH, 0xc13f9b));
        INSTANCE.register(new SoundModifierClientDescriptor());
        INSTANCE.register(new VariablesModifierClientDescriptor());
        INSTANCE.register(new TrailModifierClientDescriptor());
        INSTANCE.register(new ArrayModifierClientDescriptor());
        INSTANCE.register(new OutlineGeometryModifierClientDescriptor());
        INSTANCE.register(new OutlineModifierClientDescriptor());
        INSTANCE.register(new GlintModifierClientDescriptor());
        INSTANCE.register(new MaterialModifierClientDescriptor());
        INSTANCE.register(new StepModifierClientDescriptor());
        INSTANCE.register(new OverlayTransformModifierClientDescriptor());
        INSTANCE.register(new OverlayPoseModifierClientDescriptor());
        INSTANCE.register(new OverlayTextureModifierClientDescriptor());
        INSTANCE.register(new TransitionTextureModifierClientDescriptor());
        INSTANCE.register(new OverlayActionsModifierClientDescriptor());
        INSTANCE.register(new ColorModifierClientDescriptor(ColorGradeModifierType.ID, Icons.COLOR, 0xe0537d, (m) -> m instanceof ColorGradeModifier ? new UIColorGradeModifierPanel() : null));
        INSTANCE.register(new ColorModifierClientDescriptor(ColorTintModifierType.ID, Icons.DROP, 0xd9822b, (m) -> m instanceof ColorTintModifier ? new UIColorTintModifierPanel() : null));
        INSTANCE.register(new ColorModifierClientDescriptor(ColorPaintModifierType.ID, Icons.BRUSH, 0x4f9d4f, (m) -> m instanceof ColorPaintModifier ? new UIColorPaintModifierPanel() : null));
        INSTANCE.register(new ColorModifierClientDescriptor(ColorGlowModifierType.ID, Icons.LIGHT, 0xe6c84a, (m) -> m instanceof ColorGlowModifier ? new UIColorGlowModifierPanel() : null));
        INSTANCE.register(new ColorModifierClientDescriptor(ColorAlphaModifierType.ID, Icons.VISIBLE, 0x8a8f9c, (m) -> m instanceof ColorAlphaModifier ? new UIColorAlphaModifierPanel() : null));
        INSTANCE.register(new ColorModifierClientDescriptor(ColorMaskModifierType.ID, Icons.SHAPES, 0x6a7fdb, (m) -> m instanceof ColorMaskModifier ? new UIColorMaskModifierPanel() : null));
    }

    private ModifierClientDescriptors()
    {
    }

    public void register(IModifierClientDescriptor descriptor)
    {
        this.descriptors.put(descriptor.getTypeId(), descriptor);
    }

    public IModifierClientDescriptor get(Link typeId)
    {
        return this.descriptors.get(typeId);
    }

    public Collection<IModifierClientDescriptor> all()
    {
        return Collections.unmodifiableCollection(this.descriptors.values());
    }
}
