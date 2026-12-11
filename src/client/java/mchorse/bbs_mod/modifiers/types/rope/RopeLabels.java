package mchorse.bbs_mod.modifiers.types.rope;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;

/** The names of the parameters of the rope modifiers, the ones of the tracks and of the panel. */
final class RopeLabels
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.rope.";
    private static final String OUTLINE = "bbs.ui.forms.editors.modifiers.var.outline.";
    private static final String SECOND = "bbs.ui.forms.editors.modifiers.var.outline_geometry.gradient_2_";
    private static final String POSITION = "bbs.ui.forms.editors.modifiers.var.color.position_";

    private RopeLabels()
    {}

    static IKey own(String id)
    {
        return L10n.lang(PREFIX + id);
    }

    static IKey tip(String id)
    {
        return L10n.lang(PREFIX + "tip." + id);
    }

    /** The name of a keyed parameter, or {@code null} for one that is not of a rope. */
    static IKey param(String id)
    {
        return switch (id)
        {
            case "curve" -> L10n.lang("bbs.ui.camera.clips.bbs:curve");
            case "thickness" -> L10n.lang(OUTLINE + "thickness");
            case "relative" -> own("relative_to_form");
            case "color_r", "color_g", "color_b", "color_a" -> L10n.lang(OUTLINE + id);
            case "color2_r", "color2_g", "color2_b", "color2_a" -> L10n.lang(SECOND + id.substring(id.length() - 1));
            case "point_x", "point_y", "point_z" -> L10n.lang(POSITION + id.substring(id.length() - 1));
            case "style", "segments", "sag", "hand", "origin_anchor", "destination_mode", "destination_replay", "destination_member", "destination_anchor", "destination_hand",
                "origin_x", "origin_y", "origin_z", "offset_x", "offset_y", "offset_z",
                "cast_rod", "bobber_origin", "bobber_destination", "bobber_size", "bobber_x", "bobber_y", "bobber_z", "bobber_texture", "bobber_dip", "particle_state", "particle_seed", "splash_chance", "splash_near",
                "splash_far", "wake_random", "wake_direction", "wake_distance", "wake_wiggle", "bite_sound",
                "waiting_particle", "waiting_arguments", "waiting_secondary", "waiting_secondary_arguments",
                "approaching_particle", "approaching_arguments", "approaching_secondary", "approaching_secondary_arguments",
                "bite_particle", "bite_arguments", "bite_secondary", "bite_secondary_arguments",
                "life_mode", "life_blocks", "pop_particle", "pop_arguments",
                "entry_particle", "entry_arguments", "entry_secondary", "entry_secondary_arguments",
                "entry_sound", "cast_sound", "reel_sound" -> own(id);
            default -> null;
        };
    }

    /** The name of a group of tracks, or {@code null} for one that is not of a rope. */
    static IKey group(String id)
    {
        return switch (id)
        {
            case "color" -> L10n.lang("bbs.ui.forms.editors.fluid.color");
            case "color2" -> own("color2");
            case "origin" -> own("origin_anchor");
            case "destination" -> own("destination_mode");
            case "shape" -> own("section_rope");
            case "bobbers" -> own("section_bobbers");
            case "habitat" -> own("section_habitat");
            case "entry_particles" -> own("section_entry");
            case "waiting_particles" -> own("state_waiting");
            case "approaching_particles" -> own("state_approaching");
            case "bite_particles" -> own("state_bite");
            case "point" -> L10n.lang("bbs.ui.camera.panels.point");
            default -> null;
        };
    }
}
