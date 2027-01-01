package mchorse.bbs_mod.modifiers.outline;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradientStops;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlinePerCube;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerRole;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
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

    /** The contour is made of the elements it reaches by render layer: the body, and the shells of an outline (Geometry). */
    @Override
    public RenderLayerRole getRenderLayerRole()
    {
        return RenderLayerRole.BOTH;
    }

    @Override
    public Modifier create()
    {
        return new OutlineModifier();
    }

    /** The ids of the group of the transform of the gradient (scale, angle and offset); the colors have {@link #gradientGroupId}. */
    public static final String GROUP_GRADIENT_TRANSFORM = "gradient_transform";

    /** The keyed rows of the modifier, without the package row: what the outline always had, then the gradient. */
    private static final List<String> DOPE_PARAMS = dopeParams();
    private static final List<DopeParamGroup> GROUPS = dopeGroups();

    private static List<String> dopeParams()
    {
        List<String> params = new ArrayList<>(List.of("color_r", "color_g", "color_b", "color_a", "thickness", OutlinePerCube.PARAM, "rainbow", "rainbow_speed", "rainbow_scale", "deterministic", "envelope"));

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            params.addAll(gradientStopParams(stop));
        }

        params.addAll(gradientTransformParams());

        return List.copyOf(params);
    }

    /** The tracks of the transform of the gradient on the screen: the scale, the angle and the offset. */
    private static List<String> gradientTransformParams()
    {
        return List.of(OutlineModifier.GRADIENT_SCALE, OutlineModifier.GRADIENT_ANGLE, OutlineModifier.GRADIENT_OFFSET);
    }

    /** The tracks of one color of the gradient: its four channels and its position. */
    private static List<String> gradientStopParams(int stop)
    {
        List<String> params = new ArrayList<>();

        for (int part = 0; part < OutlineGradientStops.PARTS.length; part++)
        {
            params.add(OutlineGradientStops.paramId(stop, part));
        }

        return params;
    }

    /** Only the gradient is grouped (one subgroup per color, and one for its transform): the rest keeps the flat rows it always had. */
    private static List<DopeParamGroup> dopeGroups()
    {
        List<DopeParamGroup> groups = new ArrayList<>();

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            groups.add(new DopeParamGroup(gradientGroupId(stop), gradientStopParams(stop)));
        }

        groups.add(new DopeParamGroup(GROUP_GRADIENT_TRANSFORM, gradientTransformParams()));

        return List.copyOf(groups);
    }

    /** The id of the group of tracks of one color of the gradient, counting the colors from 0. */
    public static String gradientGroupId(int stop)
    {
        return "gradient_" + (stop + 1);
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
    public List<DopeParamGroup> getDopeParamGroups()
    {
        return GROUPS;
    }

    /** The tracks of a color of the gradient are shown only for the colors it has. */
    @Override
    public boolean showsDopeParam(Modifier modifier, String paramId)
    {
        int stop = OutlineGradientStops.stopOf(paramId);

        return stop < 0 || !(modifier instanceof OutlineModifier outline) || stop < outline.gradientStops.shown();
    }

    @Override
    public String dopeLayoutKey(Modifier modifier)
    {
        return modifier instanceof OutlineModifier outline ? Integer.toString(outline.gradientStops.shown()) : "";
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

    @Override
    public boolean supportsEnvelope()
    {
        return true;
    }

    @Override
    public boolean supportsIncludeBodyParts()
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
