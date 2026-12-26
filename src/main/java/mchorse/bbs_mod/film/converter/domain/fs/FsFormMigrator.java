package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsFields;

import java.util.Map;

/** The fields of a form, of its animation states and of its body parts, at any depth. */
public final class FsFormMigrator
{
    /** Fields a form has in BBS FS and not in 3.0, with the value that changes nothing. */
    private static final Map<String, Object> UNSUPPORTED = Map.ofEntries(
        Map.entry("pickable", true), Map.entry("disabled_tracks", ""), Map.entry("render_layer", 0), Map.entry("render_last", false),
        Map.entry("additive_color", false), Map.entry("cem_sitting", false), Map.entry("cem_tamed", false),
        Map.entry("cem_aggressive", false), Map.entry("cem_on_shoulder", false), Map.entry("cem_burning", false), Map.entry("cem_in_lava", false),
        Map.entry("cem_climbing", false), Map.entry("cem_crawling", false), Map.entry("cem_health", 1F)
    );
    /** The same for a body part: which parts of the matrix of its bone it follows. */
    private static final Map<String, Object> UNSUPPORTED_PART = Map.of("inheritPosition", true, "inheritRotation", true, "inheritScale", true);

    private FsFormMigrator()
    {}

    /**
     * @param form     the form to change
     * @param original the same form before the conversion, which the paths are read from
     * @param place    where the form is in the replay, by the positions of the body parts
     */
    public static void migrate(MapType form, MapType original, String place, FsReferences references, FsModifiers modifiers, MigrationContext context)
    {
        String path = context.getPath();

        FsFields.drop(form, UNSUPPORTED, context);
        FsFormTypes.fields(form, context);

        if (form.get("anchor") instanceof MapType anchor)
        {
            context.path(path + ".anchor");
            FsAnchorMigrator.migrate(anchor, references, context);
            context.path(path);
        }

        FsOverlayColors.migrate(form, place, modifiers, context);
        FsMaterials.migrate(form, place, modifiers, context);
        states(form, original, place, references, modifiers, context);

        ListType parts = FsReferences.parts(form);
        ListType originals = FsReferences.parts(original);

        for (int i = 0; i < parts.size(); i++)
        {
            context.path(path + ".parts[" + i + "]");

            if (!(parts.get(i) instanceof MapType part))
            {
                context.issue("invalid_entry", "part");

                continue;
            }

            if (part.has("id"))
            {
                part.put("uid", part.get("id"));
                part.remove("id");
            }

            FsFields.drop(part, UNSUPPORTED_PART, context);

            if (part.get("form") instanceof MapType child)
            {
                context.path(path + ".parts[" + i + "].form");
                migrate(child, originals.getMap(i).getMap("form"), FsModifiers.child(place, i), references, modifiers, context);
            }
        }

        context.path(path);
        context.addForm();
    }

    private static void states(MapType form, MapType original, String place, FsReferences references, FsModifiers modifiers, MigrationContext context)
    {
        String path = context.getPath();
        ListType states = form.getList("states");

        for (int i = 0; i < states.size(); i++)
        {
            if (states.get(i) instanceof MapType state && state.get("properties") instanceof MapType properties)
            {
                context.path(path + ".states[" + i + "]");
                FsTrackFlattener.migrate(state, properties, original, place, references, modifiers, context);
            }
        }

        context.path(path);
    }
}
