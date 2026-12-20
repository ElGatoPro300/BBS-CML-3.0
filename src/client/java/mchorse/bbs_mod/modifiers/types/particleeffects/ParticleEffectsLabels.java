package mchorse.bbs_mod.modifiers.types.particleeffects;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;

/** The names of the parameters of the Particle effects modifier, the ones of the tracks and of the panel. */
final class ParticleEffectsLabels
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.particle_effects.";
    private static final String PARTICLE = "bbs.ui.forms.editors.vanilla_particle.";
    private static final String POSITION = "bbs.ui.forms.editors.modifiers.var.color.position_";

    private ParticleEffectsLabels()
    {}

    static IKey own(String id)
    {
        return L10n.lang(PREFIX + id);
    }

    static IKey tip(String id)
    {
        return L10n.lang(PREFIX + "tip." + id);
    }

    /** The name of a keyed parameter, or {@code null} for one that is not of this modifier. */
    static IKey param(String id)
    {
        return switch (id)
        {
            case "mode", "chance", "area_mode", "area_x", "area_y", "area_z", "velocity_x", "velocity_y", "velocity_z" -> own(id);
            case "count", "frequency", "shape", "scatter" -> L10n.lang(PARTICLE + id);
            case "radius" -> L10n.lang(PARTICLE + "shape.radius");
            case "particle" -> L10n.lang(PARTICLE + "editor.title");
            case "arguments" -> L10n.lang(PARTICLE + "editor.arguments");
            case "offset_x", "offset_y", "offset_z" -> L10n.lang(POSITION + id.substring(id.length() - 1));
            case "seed" -> L10n.lang("bbs.ui.forms.editors.modifiers.rope.particle_seed");
            default -> null;
        };
    }

    /** The name of a group of tracks, or {@code null} for one that is not of this modifier. */
    static IKey group(String id)
    {
        return switch (id)
        {
            case "emission" -> L10n.lang(PARTICLE + "emission");
            case "particle" -> L10n.lang(PARTICLE + "editor.title");
            case "area" -> own("section_area");
            case "velocity" -> L10n.lang(PARTICLE + "velocity");
            default -> null;
        };
    }
}
