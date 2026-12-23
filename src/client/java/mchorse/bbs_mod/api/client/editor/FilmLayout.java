package mchorse.bbs_mod.api.client.editor;

import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;

import java.util.Set;

/**
 * How the panels of the film editor are arranged.
 *
 * @param root the tree of splits and tabs, whose leaves are the ids of {@link #PREVIEW} and the others
 * @param hiddenPanels the panels that are not in the tree on purpose; one that is in neither is put back by the editor
 * @param unlocked whether the user can move and resize the panels
 */
@Experimental
public record FilmLayout(EditorLayoutNode root, Set<String> hiddenPanels, boolean unlocked)
{
    public static final String PREVIEW = "preview";
    public static final String CAMERA_TIMELINE = "main";
    public static final String REPLAY_TIMELINE = "replayTimeline";
    public static final String ACTION_TIMELINE = "actionTimeline";
    public static final String INSPECTOR = "editArea";
    public static final String ACTORS = "replaysList";
    public static final String ACTOR_PROPERTIES = "replayProps";

    /** Copied, as the editor changes the tree it was given when a split is dragged */
    public FilmLayout
    {
        root = EditorLayoutNode.fromData(root.toData());
        hiddenPanels = Set.copyOf(hiddenPanels);
    }

    /** The layout that BBS starts with */
    public static FilmLayout createDefault()
    {
        return new FilmLayout(EditorLayoutNode.defaultFilmLayout(), Set.of(), true);
    }
}
