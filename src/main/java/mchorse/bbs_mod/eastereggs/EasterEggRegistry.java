package mchorse.bbs_mod.eastereggs;

import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Central domain registry of BBS CML achievements and easter eggs.
 *
 * <p>Add new jokes or secret milestones here alongside their client event overlay.</p>
 */
public final class EasterEggRegistry
{
    /* Secret UI / joke easter eggs */
    public static final String ID_CML_TOKEN = "cml_token";
    public static final String ID_KONAMI_CODE = "konami_code";
    public static final String ID_STOP_POKING = "stop_poking";
    public static final String ID_NIGHT_OWL = "night_owl";
    public static final String ID_COMPULSIVE_SAVE = "compulsive_save";
    public static final String ID_DISCO_MODE = "disco_mode";
    public static final String ID_STOLEN_ANIMATIONS = "stolen_animations";

    /* Animator / machinima achievements */
    public static final String ID_FIRST_EXPORT = "first_export";
    public static final String ID_FILM_DIRECTOR = "film_director";
    public static final String ID_CLONE_ARMY = "clone_army";
    public static final String ID_CURVE_SURGEON = "curve_surgeon";
    public static final String ID_CHAOS_ARCHITECT = "chaos_architect";
    public static final String ID_TIME_TRAVELER = "time_traveler";

    private static final Link CML_TOKEN_ICON = Link.assets("textures/cml_token.png");
    private static final Link EMERALD_MASK_ICON = Link.assets("textures/emerald_mask.png");

    private static final Map<String, EasterEggDefinition> ENTRIES = new LinkedHashMap<>();

    static
    {
        register(new EasterEggDefinition(
            ID_CML_TOKEN, EasterEggCategory.SECRET, true,
            "bbs.ui.dashboard.cml_token.title",
            "bbs.ui.achievements.cml_token.description",
            "bbs.ui.achievements.cml_token.hint",
            CML_TOKEN_ICON, null, 1D / 1000D
        ));
        register(new EasterEggDefinition(
            ID_KONAMI_CODE, EasterEggCategory.SECRET, true,
            "bbs.ui.achievements.konami_code.title",
            "bbs.ui.achievements.konami_code.description",
            "bbs.ui.achievements.konami_code.hint",
            CML_TOKEN_ICON, null, 0D
        ));
        register(new EasterEggDefinition(
            ID_STOP_POKING, EasterEggCategory.SECRET, true,
            "bbs.ui.achievements.stop_poking.title",
            "bbs.ui.achievements.stop_poking.description",
            "bbs.ui.achievements.stop_poking.hint",
            null, "exclamation", 0D
        ));
        register(new EasterEggDefinition(
            ID_NIGHT_OWL, EasterEggCategory.SECRET, true,
            "bbs.ui.achievements.night_owl.title",
            "bbs.ui.achievements.night_owl.description",
            "bbs.ui.achievements.night_owl.hint",
            null, "moon", 0D
        ));
        register(new EasterEggDefinition(
            ID_COMPULSIVE_SAVE, EasterEggCategory.SECRET, true,
            "bbs.ui.achievements.compulsive_save.title",
            "bbs.ui.achievements.compulsive_save.description",
            "bbs.ui.achievements.compulsive_save.hint",
            null, "saved", 0D
        ));
        register(new EasterEggDefinition(
            ID_DISCO_MODE, EasterEggCategory.SECRET, true,
            "bbs.ui.achievements.disco_mode.title",
            "bbs.ui.achievements.disco_mode.description",
            "bbs.ui.achievements.disco_mode.hint",
            null, "bucket", 0D
        ));
        register(new EasterEggDefinition(
            ID_STOLEN_ANIMATIONS, EasterEggCategory.SECRET, true,
            "bbs.ui.achievements.stolen_animations.title",
            "bbs.ui.achievements.stolen_animations.description",
            "bbs.ui.achievements.stolen_animations.hint",
            EMERALD_MASK_ICON, null, 0D
        ));

        register(new EasterEggDefinition(
            ID_FIRST_EXPORT, EasterEggCategory.ANIMATOR, false,
            "bbs.ui.achievements.first_export.title",
            "bbs.ui.achievements.first_export.description",
            "bbs.ui.achievements.first_export.hint",
            null, "video_camera", 0D
        ));
        register(new EasterEggDefinition(
            ID_FILM_DIRECTOR, EasterEggCategory.ANIMATOR, false,
            "bbs.ui.achievements.film_director.title",
            "bbs.ui.achievements.film_director.description",
            "bbs.ui.achievements.film_director.hint",
            null, "film", 0D
        ));
        register(new EasterEggDefinition(
            ID_CLONE_ARMY, EasterEggCategory.ANIMATOR, false,
            "bbs.ui.achievements.clone_army.title",
            "bbs.ui.achievements.clone_army.description",
            "bbs.ui.achievements.clone_army.hint",
            null, "user", 0D
        ));
        register(new EasterEggDefinition(
            ID_CURVE_SURGEON, EasterEggCategory.ANIMATOR, false,
            "bbs.ui.achievements.curve_surgeon.title",
            "bbs.ui.achievements.curve_surgeon.description",
            "bbs.ui.achievements.curve_surgeon.hint",
            null, "graph", 0D
        ));
        register(new EasterEggDefinition(
            ID_CHAOS_ARCHITECT, EasterEggCategory.ANIMATOR, false,
            "bbs.ui.achievements.chaos_architect.title",
            "bbs.ui.achievements.chaos_architect.description",
            "bbs.ui.achievements.chaos_architect.hint",
            null, "all_directions", 0D
        ));
        register(new EasterEggDefinition(
            ID_TIME_TRAVELER, EasterEggCategory.ANIMATOR, false,
            "bbs.ui.achievements.time_traveler.title",
            "bbs.ui.achievements.time_traveler.description",
            "bbs.ui.achievements.time_traveler.hint",
            null, "undo", 0D
        ));
    }

    private EasterEggRegistry()
    {}

    public static void register(EasterEggDefinition definition)
    {
        if (definition == null || definition.id() == null || definition.id().isEmpty())
        {
            return;
        }

        ENTRIES.put(definition.id(), definition);
    }

    public static List<EasterEggDefinition> all()
    {
        return Collections.unmodifiableList(new ArrayList<>(ENTRIES.values()));
    }

    public static List<EasterEggDefinition> byCategory(EasterEggCategory category)
    {
        List<EasterEggDefinition> list = new ArrayList<>();

        for (EasterEggDefinition definition : ENTRIES.values())
        {
            if (definition.category() == category)
            {
                list.add(definition);
            }
        }

        return list;
    }

    public static EasterEggDefinition byId(String id)
    {
        return id == null ? null : ENTRIES.get(id);
    }
}
