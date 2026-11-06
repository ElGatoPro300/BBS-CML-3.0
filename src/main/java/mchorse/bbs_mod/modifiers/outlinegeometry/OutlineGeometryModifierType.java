package mchorse.bbs_mod.modifiers.outlinegeometry;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;

/**
 * Type of {@link OutlineGeometryModifier}. Data only for now: the walk that feeds {@link OutlineGeometryTable}, the panel
 * and the renderer arrive in the following phases of the Outline (Geometry) blueprint.
 */
public class OutlineGeometryModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("outline_geometry");

    /** The keyed rows of the modifier, without the package row: the main color, the width, the rainbow and the six side colors. */
    private static final List<String> DOPE_PARAMS = dopeParams();

    private static List<String> dopeParams()
    {
        List<String> params = new ArrayList<>(List.of("color_r", "color_g", "color_b", "color_a", "width", "rainbow_speed", "rainbow_scale"));

        for (OutlineFace face : OutlineFace.values())
        {
            for (String channel : OutlineFace.CHANNELS)
            {
                params.add(face.paramId(channel));
            }
        }

        return List.copyOf(params);
    }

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

    @Override
    public Modifier create()
    {
        return new OutlineGeometryModifier();
    }

    @Override
    public List<String> getAnimatableParams()
    {
        List<String> params = new ArrayList<>(DOPE_PARAMS);

        params.add("enabled");

        return params;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        /* "enabled" is the package row; listing it as a child too would show and sync the same channel twice */
        return DOPE_PARAMS;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return OutlineGeometryVariables.ALL;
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
