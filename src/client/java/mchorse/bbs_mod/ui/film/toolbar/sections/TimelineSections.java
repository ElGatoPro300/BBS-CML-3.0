package mchorse.bbs_mod.ui.film.toolbar.sections;

import mchorse.bbs_mod.modifiers.ui.timeline.UIModifiersTimelineView;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarItem;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarSection;
import mchorse.bbs_mod.ui.film.variables.UIVariablesTimelinePanel;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Which sections each keyframe timeline of the film editor has. The replay timeline builds its own. */
public final class TimelineSections
{
    private TimelineSections()
    {}

    /** Keyframe editors embedded in a clip timeline. */
    public static List<ToolbarSection> embedded(UIFilmPanel film, Supplier<UIKeyframes> keyframes)
    {
        return film(film, KeyframeSections.build(keyframes, List.of(), List.of()));
    }

    public static List<ToolbarSection> modifiers(UIFilmPanel film, UIModifiersTimelineView view)
    {
        return film(film, KeyframeSections.build(view::getKeyframes, modifierItems(view), null));
    }

    public static List<ToolbarSection> variables(UIFilmPanel film, UIVariablesTimelinePanel panel)
    {
        return film(film, KeyframeSections.build(panel::getKeyframes, variableItems(panel), null));
    }

    public static List<ToolbarItem> modifierItems(UIModifiersTimelineView view)
    {
        return List.of(
            ToolbarItem.action(UIKeys.FORMS_EDITORS_MODIFIERS_ADD, view::openAddModifier).icon(Icons.ADD).enabledIf(view::canAddModifier),
            ToolbarItem.action(UIKeys.FORMS_EDITORS_MODIFIERS_FOLDER_ADD, view::addFolder).icon(Icons.FOLDER).enabledIf(view::canAddFolder)
        );
    }

    public static List<ToolbarItem> variableItems(UIVariablesTimelinePanel panel)
    {
        return List.of(ToolbarItem.action(UIKeys.FILM_VARIABLES_ADD, panel::addVariable).icon(Icons.ADD).enabledIf(panel::canAddVariable));
    }

    /** Playback and history of the film editor around the sections of a timeline. */
    private static List<ToolbarSection> film(UIFilmPanel film, List<ToolbarSection> own)
    {
        List<ToolbarSection> sections = new ArrayList<>();

        sections.add(ReplaySections.replay(film));
        sections.addAll(own);
        sections.add(HistorySection.history(film));

        return sections;
    }
}
