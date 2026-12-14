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
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.utils.presets.PresetManager;

import java.util.HashSet;
import java.util.List;

/**
 * The three layouts of the film editor that 2.2 shipped: Premiere style, and the horizontal and the vertical one that keep only what a
 * short video needs. They are written into the layout presets of the user once, as presets like any other that can be changed or deleted,
 * with the name in the language that was on at that time; the welcome wizard can also set one of them as the layout straight away.
 */
public final class FilmLayoutPresets
{
    private static final String REPLAY_TIMELINE = "replayTimeline";
    private static final String ACTION_TIMELINE = "actionTimeline";
    private static final String CAMERA_TIMELINE = "main";

    /** The layouts that come with the mod, with the size of the picture that each one is meant for and the panels it leaves out. */
    public enum Layout
    {
        PREMIERE(UIKeys.FILM_LAYOUT_PRESET_PREMIERE, 1920, 1080, List.of()),
        HORIZONTAL(UIKeys.FILM_LAYOUT_PRESET_HORIZONTAL, 1920, 1080, List.of()),
        VERTICAL(UIKeys.FILM_LAYOUT_PRESET_VERTICAL, 1080, 1920, List.of(FilmDockRequiredPanels.REPLAY_PROPS));

        public final IKey label;
        public final int width;
        public final int height;
        public final List<String> hidden;

        Layout(IKey label, int width, int height, List<String> hidden)
        {
            this.label = label;
            this.width = width;
            this.height = height;
            this.hidden = hidden;
        }

        public EditorLayoutNode root()
        {
            return switch (this)
            {
                case PREMIERE -> premiere();
                case HORIZONTAL -> horizontal();
                case VERTICAL -> vertical();
            };
        }

        /** Makes it the layout of the film editor, as choosing it from the presets does (the size of a picture belongs to each film, so it is left to them). */
        public void apply()
        {
            BBSSettings.editorLayoutSettings.setHiddenPanels(ValueEditorLayout.FILM, new HashSet<>(this.hidden));
            BBSSettings.editorLayoutSettings.setFilmLayoutRoot(this.root());
        }
    }

    private FilmLayoutPresets()
    {}

    /** Back to the layout the editor starts with, as resetting the layout does. */
    public static void restoreDefault()
    {
        BBSSettings.editorLayoutSettings.setHiddenPanels(ValueEditorLayout.FILM, new HashSet<>());
        BBSSettings.editorLayoutSettings.setFilmLayoutRoot(EditorLayoutNode.defaultFilmLayout());
    }

    /** Writes the layouts that are not there yet, the first time only: whoever removes one does not get it back. */
    public static void seed(PresetManager manager)
    {
        if (BBSSettings.filmLayoutPresetsSeeded == null || BBSSettings.filmLayoutPresetsSeeded.get())
        {
            return;
        }

        for (Layout layout : Layout.values())
        {
            write(manager, layout);
        }

        BBSSettings.filmLayoutPresetsSeeded.set(true);
    }

    /** Edit area and timelines on the left, the preview next to them, and the replays under it all. */
    private static EditorLayoutNode premiere()
    {
        return new SplitterNode(false, 0.871F,
            new SplitterNode(true, 0.566F,
                new SplitterNode(false, 0.549F, timelines(REPLAY_TIMELINE, false), new PanelNode("preview")),
                new SplitterNode(false, 0.314F, new PanelNode("editArea"), new PanelNode(CAMERA_TIMELINE))),
            replays());
    }

    /** The preview and the timelines side by side over the edit area and the replays. */
    private static EditorLayoutNode horizontal()
    {
        return new SplitterNode(false, 0.738F,
            new SplitterNode(true, 0.521F, new PanelNode("preview"), timelines(CAMERA_TIMELINE, true)),
            new SplitterNode(true, 0.503F, new PanelNode("editArea"), replays()));
    }

    /** For a tall picture: the preview takes the lower part, and the edit area, the replays and the timelines share the rest. */
    private static EditorLayoutNode vertical()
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

    private static void write(PresetManager manager, Layout layout)
    {
        /* A preset name is a file name, and these end in the name of a video format with a slash in it */
        String id = layout.label.get().replace('/', '-').replaceAll("[\\\\:*?\"<>|]", "").trim();

        if (id.isEmpty() || manager.exists(id))
        {
            return;
        }

        MapType data = new MapType();
        MapType size = new MapType();
        ListType hiddenPanels = new ListType();

        size.putInt("width", layout.width);
        size.putInt("height", layout.height);
        layout.hidden.forEach(panel -> hiddenPanels.add(new StringType(panel)));
        data.put("film_layout", layout.root().toData());
        data.put("hidden_panels", hiddenPanels);
        data.put("resolution", size);
        manager.save(id, data);
    }
}
