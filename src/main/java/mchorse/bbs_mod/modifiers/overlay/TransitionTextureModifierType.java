package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;

/** Type of {@link TransitionTextureModifier}: a Texture Overlay (hosts, scopes and tracks) with the parameters of a transition. */
public class TransitionTextureModifierType extends OverlayTextureModifierType
{
    public static final Link ID = Link.bbs("transition_texture");
    /** The group of tracks of the color of the flash. */
    public static final String GROUP_FLASH_COLOR = "flash_color";

    /** The group of tracks of the origin of a dissipation. */
    public static final String GROUP_ORIGIN = "origin";

    private static final List<String> ORIGIN = List.of("origin_x", "origin_y", "origin_z");
    private static final List<String> FLASH_COLOR = List.of("flash_r", "flash_g", "flash_b");
    private static final List<String> DOPE_TRACKS = List.of(
        "envelope", "mode", "reverse", "block_size", "flash", "flash_r", "flash_g", "flash_b", "flash_width", "flash_hardness",
        "pbr_glow", "pbr_glow_strength", "pbr_format", "replace", "origin_x", "origin_y", "origin_z", "edge_hardness", "wave_shape", "wave_texture", "wave_depth", "wave_rotation", "wave_width", "wave_height", "pose_snapshot", "origin_source", "origin_replay", "hide_below"
    );
    private static final List<DopeParamGroup> GROUPS = List.of(new DopeParamGroup(GROUP_FLASH_COLOR, FLASH_COLOR), new DopeParamGroup(GROUP_ORIGIN, ORIGIN));

    @Override
    public Link getId()
    {
        return ID;
    }

    @Override
    public Modifier create()
    {
        return new TransitionTextureModifier();
    }

    @Override
    public List<String> getAnimatableParams()
    {
        List<String> params = new ArrayList<>(DOPE_TRACKS);

        params.add("enabled");

        return params;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        return DOPE_TRACKS;
    }

    @Override
    public List<DopeParamGroup> getDopeParamGroups()
    {
        return GROUPS;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return TransitionTextureVariables.ALL;
    }
}
