import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode.PanelNode;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode.SplitterNode;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode.StackNode;
import mchorse.bbs_mod.settings.values.ui.PanelPlacement;
import mchorse.bbs_mod.ui.film.FilmDockRequiredPanels;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pure-Java checks that the film layout normalizer honors the merged Actors + Properties mode. */
public final class FilmMergedLayoutCheck
{
    private static final String LIST = FilmDockRequiredPanels.REPLAYS_LIST;
    private static final String PROPS = FilmDockRequiredPanels.REPLAY_PROPS;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static boolean has(EditorLayoutNode root, String id)
    {
        return PanelPlacement.leafIds(root).contains(id);
    }

    private static EditorLayoutNode ensure(EditorLayoutNode root, Set<String> hidden, boolean merged, PanelPlacement placement)
    {
        return FilmDockRequiredPanels.ensureForMode(root, hidden, merged, placement);
    }

    public static void main(String[] args)
    {
        EditorLayoutNode film = EditorLayoutNode.defaultFilmLayout();
        Set<String> none = new HashSet<>();
        require(!has(ensure(film, none, false, null), "free_camera"), "A new layout automatically added the optional free camera");
        EditorLayoutNode withCamera = EditorLayoutNode.copyWithInsertSplitAt(film, "preview", "free_camera", EditorLayoutNode.EDGE_RIGHT);
        require(has(ensure(withCamera, none, false, null), "free_camera"), "A saved free-camera panel was removed");
        EditorLayoutNode legacyCamera = EditorLayoutNode.copyWithSwappedPanels(withCamera, "free_camera", "bbs_bonus:free_camera");
        require(has(ensure(legacyCamera, none, false, null), "free_camera"), "A legacy free-camera panel was not preserved");
        require(!has(ensure(withCamera, Set.of("free_camera"), false, null), "free_camera"), "An intentionally hidden camera came back");


        /* Separate mode behaves as before: the default layout is already complete */
        EditorLayoutNode separate = ensure(film, none, false, null);

        require(has(separate, PROPS) && has(separate, LIST), "Separate mode lost a panel");
        require(separate.toData().toString().equals(film.toData().toString()), "Separate mode changed a complete layout");

        /* Merged: Properties never appears, the list and every other panel stay */
        EditorLayoutNode merged = ensure(film, none, true, null);

        require(!has(merged, PROPS), "Merged mode kept the properties panel");
        require(has(merged, LIST) && has(merged, "preview") && has(merged, "editArea") && has(merged, "main")
            && has(merged, "replayTimeline") && has(merged, "actionTimeline"), "Merged mode dropped another panel");

        /* Idempotent: normalizing twice changes nothing, so setup never rewrites the layout in a loop */
        require(ensure(merged, none, true, null).toData().toString().equals(merged.toData().toString()), "Merged ensure is not idempotent");

        /* Properties hidden: stays out in both modes; the hidden id is not consumed by merging */
        Set<String> hiddenProps = new HashSet<>(List.of(PROPS));

        require(!has(ensure(film, hiddenProps, false, null), PROPS), "Hidden properties came back in separate mode");
        require(!has(ensure(film, hiddenProps, true, null), PROPS), "Hidden properties came back in merged mode");

        /* List hidden while merged: both are gone, nothing else is */
        Set<String> hiddenList = new HashSet<>(List.of(LIST));
        EditorLayoutNode noList = ensure(film, hiddenList, true, null);

        require(!has(noList, LIST) && !has(noList, PROPS), "Hiding the merged panel left a leaf behind");
        require(has(noList, "preview"), "Hiding the merged panel removed another panel");

        /* Unmerging puts Properties back where it was, not at the default spot */
        PanelPlacement where = new PanelPlacement(List.of("main"), EditorLayoutNode.EDGE_LEFT, 0.4F, false);
        EditorLayoutNode back = ensure(merged, none, false, where);

        require(has(back, PROPS), "Unmerging did not bring Properties back");

        List<String> order = PanelPlacement.leafIds(back);

        require(order.indexOf(PROPS) + 1 == order.indexOf("main"), "Unmerging ignored the remembered spot: " + order);

        /* Without a remembered spot, the old behaviour: above the list */
        EditorLayoutNode defaultBack = ensure(merged, none, false, null);
        List<String> defaultOrder = PanelPlacement.leafIds(defaultBack);

        require(defaultOrder.indexOf(PROPS) + 1 == defaultOrder.indexOf(LIST), "Default spot changed: " + defaultOrder);

        /* A remembered spot whose neighbours are gone falls back below the list, never a hole */
        EditorLayoutNode ghost = ensure(merged, none, false, new PanelPlacement(List.of("ghost"), EditorLayoutNode.EDGE_TOP, 0.5F, false));
        List<String> ghostOrder = PanelPlacement.leafIds(ghost);

        require(has(ghost, PROPS) && ghostOrder.indexOf(LIST) + 1 == ghostOrder.indexOf(PROPS), "Lost neighbours did not fall back below the list: " + ghostOrder);

        /* Properties inside a stack with other panels is stripped and the stack survives */
        EditorLayoutNode stacked = new SplitterNode(false, 0.5F, new StackNode(List.of(LIST, PROPS), PROPS), new PanelNode("preview"));
        EditorLayoutNode stackedMerged = ensure(stacked, none, true, null);

        require(!has(stackedMerged, PROPS) && has(stackedMerged, LIST) && has(stackedMerged, "preview"), "Stack was not stripped cleanly");

        /* Properties was the only panel: the merged one stands in (never an empty layout) */
        EditorLayoutNode only = ensure(new PanelNode(PROPS), none, true, null);

        require(has(only, LIST) && !has(only, PROPS), "Lone properties layout was not rescued");

        /* A 2.2 layout without Properties, loaded in separate mode, gets it back */
        EditorLayoutNode legacy = new SplitterNode(false, 0.5F, new PanelNode(LIST), new PanelNode("preview"));

        require(has(ensure(legacy, none, false, null), PROPS), "Separate mode did not complete a layout missing Properties");
        require(!has(ensure(legacy, none, true, null), PROPS), "Merged mode completed Properties");

        System.out.println("PASS: film layout normalization honors merged mode");
    }
}
