package mchorse.bbs_mod.modifiers.rope;

import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerRole;

import java.util.ArrayList;
import java.util.List;

/** What the types of the rope modifiers share: their tracks, their render layer role and their envelope. */
public abstract class RopeModifierType implements IModifierType
{
    /** One group per section of the panel; the thickness and the envelope stay as plain rows. */
    private static final List<DopeParamGroup> GROUPS = List.of(
        new DopeParamGroup("destination", List.of("destination_mode", "destination_replay", "destination_member", "destination_anchor", "destination_hand",
            "offset_x", "offset_y", "offset_z")),
        new DopeParamGroup("point", List.of("point_x", "point_y", "point_z", "relative")),
        new DopeParamGroup("origin", List.of("origin_anchor", "hand", "origin_x", "origin_y", "origin_z")),
        new DopeParamGroup("shape", List.of("curve", "style", "sag", "segments")),
        new DopeParamGroup("color", List.of("color_r", "color_g", "color_b", "color_a")),
        new DopeParamGroup("color2", List.of("color2_r", "color2_g", "color2_b", "color2_a"))
    );

    /** Every keyed row but the package one. */
    private static final List<String> DOPE_PARAMS = List.of(
        "curve", "style", "segments", "thickness", "sag",
        "color_r", "color_g", "color_b", "color_a", "color2_r", "color2_g", "color2_b", "color2_a",
        "hand", "origin_anchor", "origin_x", "origin_y", "origin_z",
        "destination_mode", "destination_replay", "destination_member", "destination_anchor", "destination_hand", "offset_x", "offset_y", "offset_z",
        "point_x", "point_y", "point_z", "relative", "envelope"
    );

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
        return DOPE_PARAMS;
    }

    @Override
    public List<DopeParamGroup> getDopeParamGroups()
    {
        return GROUPS;
    }

    @Override
    public boolean supportsEnvelope()
    {
        return true;
    }

    /** The ropes are elements of their own: other effects reach them by their layers. */
    @Override
    public RenderLayerRole getRenderLayerRole()
    {
        return RenderLayerRole.SOURCE;
    }
}
