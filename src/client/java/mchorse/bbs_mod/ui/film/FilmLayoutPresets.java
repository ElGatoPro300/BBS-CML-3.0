package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode.PanelNode;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode.SplitterNode;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode.StackNode;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.utils.presets.PresetManager;

import java.util.List;

/**
 * The three layouts of the film editor that 2.2 shipped: Premiere style, and the horizontal and the vertical one that keep only what a
 * short video needs. They are written into the layout presets of the user once, as presets like any other that can be changed or deleted,
 * with the name in the language that was on at that time.
 */
public final class FilmLayoutPresets
{
    private static final String REPLAY_TIMELINE = "replayTimeline";
    private static final String ACTION_TIMELINE = "actionTimeline";
    private static final String CAMERA_TIMELINE = "main";

    private FilmLayoutPresets()
    {}

    /** Writes the layouts that are not there yet, the first time only: whoever removes one does not get it back. */
    public static void seed(PresetManager manager)
    {
        if (BBSSettings.filmLayoutPresetsSeeded == null || BBSSettings.filmLayoutPresetsSeeded.get())
        {
            return;
        }

        write(manager, UIKeys.FILM_LAYOUT_PRESET_PREMIERE, premiere(), 1920, 1080, List.of());
        write(manager, UIKeys.FILM_LAYOUT_PRESET_HORIZONTAL, horizontal(), 1920, 1080, List.of());
        write(manager, UIKeys.FILM_LAYOUT_PRESET_VERTICAL, vertical(), 1080, 1920, List.of(FilmDockRequiredPanels.REPLAY_PROPS));
        BBSSettings.filmLayoutPresetsSeeded.set(true);
    }

    /** Edit area and timelines on the left, the preview next to them, and the replays under it all. */
    static EditorLayoutNode premiere()
    {
        return new SplitterNode(false, 0.871F,
            new SplitterNode(true, 0.566F,
                new SplitterNode(false, 0.549F, timelines(REPLAY_TIMELINE, false), new PanelNode("preview")),
                new SplitterNode(false, 0.314F, new PanelNode("editArea"), new PanelNode(CAMERA_TIMELINE))),
            replays());
    }

    /** The preview and the timelines side by side over the edit area and the replays. */
    static EditorLayoutNode horizontal()
    {
        return new SplitterNode(false, 0.738F,
            new SplitterNode(true, 0.521F, new PanelNode("preview"), timelines(CAMERA_TIMELINE, true)),
            new SplitterNode(true, 0.503F, new PanelNode("editArea"), replays()));
    }

    /** For a tall picture: the preview takes the lower part, and the edit area, the replays and the timelines share the rest. */
    static EditorLayoutNode vertical()
    {
        return new SplitterNode(false, 0.654F,
            new SplitterNode(false, 0.296F,
                new SplitterNode(true, 0.5F, new PanelNode("editArea"), replays()),
                timelines(CAMERA_TIMELINE, true)),
            new PanelNode("preview"));
    }

    private static EditorLayoutNode replays()
    {
        return new SplitterNode(true, 0.65F, new PanelNode(FilmDockRequiredPanels.REPLAYS_LIST), new PanelNode(FilmDockRequiredPanels.REPLAY_PROPS));
    }

    private static EditorLayoutNode timelines(String active, boolean withCamera)
    {
        List<String> ids = withCamera
            ? List.of(CAMERA_TIMELINE, REPLAY_TIMELINE, UIFilmPanel.PANEL_POV_TIMELINE_ID, ACTION_TIMELINE)
            : List.of(REPLAY_TIMELINE, UIFilmPanel.PANEL_POV_TIMELINE_ID, ACTION_TIMELINE);

        return new StackNode(ids, active);
    }

    private static void write(PresetManager manager, IKey name, EditorLayoutNode root, int width, int height, List<String> hidden)
    {
        /* A preset name is a file name, and these end in the name of a video format with a slash in it */
        String id = name.get().replace('/', '-').replaceAll("[\\\\:*?\"<>|]", "").trim();

        if (id.isEmpty() || manager.exists(id))
        {
            return;
        }

        MapType data = new MapType();
        MapType size = new MapType();
        ListType hiddenPanels = new ListType();

        size.putInt("width", width);
        size.putInt("height", height);
        hidden.forEach(panel -> hiddenPanels.add(new StringType(panel)));
        data.put("film_layout", root.toData());
        data.put("hidden_panels", hiddenPanels);
        data.put("resolution", size);
        manager.save(id, data);
    }
}
