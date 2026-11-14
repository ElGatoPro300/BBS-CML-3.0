package mchorse.bbs_mod.modifiers.outline;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerRole;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

/**
 * Type of {@link OutlineModifier}. Data only for now: the panel, the strings and the renderer that reads the modifier
 * arrive in the following phases of the outline blueprint.
 */
public class OutlineModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("outline");

    @Override
    public Link getId()
    {
        return ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.APPEARANCE;
    }

    /** The halo is made of the elements it reaches by render layer: the body, and the shells of an outline (Geometry) that belong to other layers. */
    @Override
    public RenderLayerRole getRenderLayerRole()
    {
        return RenderLayerRole.EFFECT;
    }

    @Override
    public Modifier create()
    {
        return new OutlineModifier();
    }

    @Override
    public List<String> getAnimatableParams()
    {
        return List.of("color_r", "color_g", "color_b", "color_a", "thickness", "rainbow", "rainbow_speed", "rainbow_scale", "deterministic", "enabled");
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        /* "enabled" is the package row; listing it as a child too would show and sync the same channel twice */
        return List.of("color_r", "color_g", "color_b", "color_a", "thickness", "rainbow", "rainbow_speed", "rainbow_scale", "deterministic");
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return OutlineVariables.ALL;
    }

    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM, ModifierScope.LIMB);
    }

    /** A Form-scope outline covers the whole subtree of its form, body parts of any kind included. */
    @Override
    public boolean reachesBodyPartsInFormScope(Modifier modifier)
    {
        return true;
    }

    /** A particle form has no closed geometry to outline. */
    @Override
    public ModifierCompatibility evaluateFormSupport(FormCapabilities form)
    {
        return ModifierCompatibility.rejectFormType(form, FormCapabilities.PARTICLE_FORM_TYPE_ID);
    }
}
