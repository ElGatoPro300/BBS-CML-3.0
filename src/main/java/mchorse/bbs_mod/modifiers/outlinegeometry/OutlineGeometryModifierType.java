package mchorse.bbs_mod.modifiers.outlinegeometry;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlinePerCube;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerRole;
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

    /** The ids of the groups of tracks: the main color, the rainbow, and the six sides ({@code face_<side>}). */
    public static final String GROUP_COLOR = "color";
    public static final String GROUP_RAINBOW = "rainbow";
    public static final String GROUP_TEXTURE = "texture";
    public static final String GROUP_GLOW = "glow";
    public static final String GROUP_GRADIENT_TRANSFORM = "gradient_transform";
    public static final String GROUP_RAINBOW_TRANSFORM = "rainbow_transform";
    private static final List<DopeParamGroup> GROUPS = dopeGroups();

    private static List<String> dopeParams()
    {
        List<String> params = new ArrayList<>(List.of("color_r", "color_g", "color_b", "color_a", "width", OutlinePerCube.PARAM, "rainbow_speed", "rainbow_scale", "rainbow_gradient", "rainbow_phase", "deterministic", "texture_mix", OutlineGeometryModifier.TEXTURE, "glow", "glow_radius", "envelope"));

        for (OutlineFace face : OutlineFace.values())
        {
            for (String channel : OutlineFace.CHANNELS)
            {
                params.add(face.paramId(channel));
            }
        }

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            params.addAll(gradientStopParams(stop));
        }

        params.addAll(gradientTransformParams());
        params.addAll(List.of(OutlineGeometryModifier.RAINBOW_TRANSFORM));

        return List.copyOf(params);
    }

    /** The tracks of the transform of the gradient: the nine numbers of the grid and the scale. */
    private static List<String> gradientTransformParams()
    {
        List<String> params = new ArrayList<>(List.of(OutlineGeometryModifier.GRADIENT_TRANSFORM));

        params.add(OutlineGeometryModifier.GRADIENT_SCALE);

        return params;
    }

    /** The tracks of one color of the gradient: its four channels and its position. */
    private static List<String> gradientStopParams(int stop)
    {
        List<String> params = new ArrayList<>();

        for (int part = 0; part < OutlineGeometryModifier.GRADIENT_PARTS.length; part++)
        {
            params.add(OutlineGeometryModifier.gradientParamId(stop, part));
        }

        return params;
    }

    private static List<DopeParamGroup> dopeGroups()
    {
        List<DopeParamGroup> groups = new ArrayList<>();

        groups.add(new DopeParamGroup(GROUP_COLOR, List.of("color_r", "color_g", "color_b", "color_a")));
        groups.add(new DopeParamGroup(GROUP_RAINBOW, List.of("rainbow_speed", "rainbow_scale", "rainbow_gradient", "rainbow_phase", "deterministic")));

        for (OutlineFace face : OutlineFace.values())
        {
            List<String> channels = new ArrayList<>();

            for (String channel : OutlineFace.CHANNELS)
            {
                channels.add(face.paramId(channel));
            }

            groups.add(new DopeParamGroup(faceGroupId(face), List.copyOf(channels)));
        }

        groups.add(new DopeParamGroup(GROUP_TEXTURE, List.of("texture_mix", OutlineGeometryModifier.TEXTURE)));
        groups.add(new DopeParamGroup(GROUP_GLOW, List.of("glow", "glow_radius")));

        for (int stop = 0; stop < OutlineGradient.MAX_STOPS; stop++)
        {
            groups.add(new DopeParamGroup(gradientGroupId(stop), gradientStopParams(stop)));
        }

        groups.add(new DopeParamGroup(GROUP_GRADIENT_TRANSFORM, gradientTransformParams()));
        groups.add(new DopeParamGroup(GROUP_RAINBOW_TRANSFORM, List.of(OutlineGeometryModifier.RAINBOW_TRANSFORM)));

        return List.copyOf(groups);
    }

    /** The id of the group of tracks of one color of the gradient, counting the colors from 0. */
    public static String gradientGroupId(int stop)
    {
        return "gradient_" + (stop + 1);
    }

    /** The id of the group of tracks of the color of one side. */
    public static String faceGroupId(OutlineFace face)
    {
        return "face_" + face.id;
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

    /** The shell is an element that the effects can reach; its included layers are the ones it belongs to. */
    @Override
    public RenderLayerRole getRenderLayerRole()
    {
        return RenderLayerRole.SOURCE;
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
    public List<DopeParamGroup> getDopeParamGroups()
    {
        return GROUPS;
    }

    /** The tracks of a color of the gradient are shown only for the colors it has. */
    @Override
    public boolean showsDopeParam(Modifier modifier, String paramId)
    {
        int stop = OutlineGeometryModifier.gradientStopOf(paramId);

        return stop < 0 || !(modifier instanceof OutlineGeometryModifier outline) || stop < outline.gradientCount.get();
    }

    @Override
    public String dopeLayoutKey(Modifier modifier)
    {
        return modifier instanceof OutlineGeometryModifier outline ? Integer.toString(outline.gradientCount.get()) : "";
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

    /** The particle forms, the trail and the anchor have no closed geometry to outline (they keep the Outline (Visual)); every other form has one. */
    @Override
    public ModifierCompatibility evaluateFormSupport(FormCapabilities form)
    {
        String[] rejected = {FormCapabilities.PARTICLE_FORM_TYPE_ID, FormCapabilities.VANILLA_PARTICLE_FORM_TYPE_ID, FormCapabilities.TRAIL_FORM_TYPE_ID, FormCapabilities.ANCHOR_FORM_TYPE_ID};

        for (String id : rejected)
        {
            ModifierCompatibility compatibility = ModifierCompatibility.rejectFormType(form, id);

            if (!compatibility.isOk())
            {
                return compatibility;
            }
        }

        return ModifierCompatibility.OK;
    }
}
