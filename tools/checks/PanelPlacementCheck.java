import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode.PanelNode;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode.SplitterNode;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode.StackNode;
import mchorse.bbs_mod.settings.values.ui.PanelPlacement;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;

import java.util.List;

/** Pure-Java checks for remembering and restoring where a panel sat in a layout tree. */
public final class PanelPlacementCheck
{
    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static void requireSame(EditorLayoutNode expected, EditorLayoutNode actual, String message)
    {
        require(expected.toData().toString().equals(actual.toData().toString()),
            message + "\nexpected " + expected.toData() + "\nactual   " + actual.toData());
    }

    private static EditorLayoutNode leaf(String id)
    {
        return new PanelNode(id);
    }

    public static void main(String[] args)
    {
        /* Default film layout: removing and restoring replayProps must give the same tree */
        EditorLayoutNode film = EditorLayoutNode.defaultFilmLayout();
        PanelPlacement props = PanelPlacement.describe(film, "replayProps");

        require(props != null, "No placement for a split panel");
        require(props.getEdge() == EditorLayoutNode.EDGE_TOP, "replayProps should be recorded above its neighbour");
        require(props.getAnchorIds().equals(List.of("replaysList")), "Wrong anchor " + props.getAnchorIds());

        EditorLayoutNode removed = EditorLayoutNode.copyWithRemovedPanel(film, "replayProps");

        require(!PanelPlacement.leafIds(removed).contains("replayProps"), "Panel was not removed");
        requireSame(film, PanelPlacement.apply(removed, "replayProps", props, "replaysList"), "Default layout did not round-trip");

        /* Already present: nothing changes */
        require(PanelPlacement.apply(film, "replayProps", props, "replaysList") == film, "Present panel was inserted twice");

        /* Side by side (vertical split): the panel comes back on its own side with its ratio */
        EditorLayoutNode sideBySide = new SplitterNode(false, 0.3F, leaf("a"), new SplitterNode(true, 0.5F, leaf("b"), leaf("c")));
        PanelPlacement a = PanelPlacement.describe(sideBySide, "a");

        require(a.getEdge() == EditorLayoutNode.EDGE_LEFT && a.getRatio() == 0.3F, "Left side not recorded");
        require(a.getAnchorIds().equals(List.of("b", "c")), "Subtree neighbour not recorded as a whole: " + a.getAnchorIds());
        requireSame(sideBySide, PanelPlacement.apply(EditorLayoutNode.copyWithRemovedPanel(sideBySide, "a"), "a", a, "b"),
            "Panel next to a subtree did not round-trip");

        /* Second side keeps its own ratio and edge */
        EditorLayoutNode bottom = new SplitterNode(true, 0.7F, leaf("a"), leaf("b"));
        PanelPlacement b = PanelPlacement.describe(bottom, "b");

        require(b.getEdge() == EditorLayoutNode.EDGE_BOTTOM && b.getRatio() == 0.7F, "Bottom side not recorded");
        requireSame(bottom, PanelPlacement.apply(EditorLayoutNode.copyWithRemovedPanel(bottom, "b"), "b", b, "a"), "Bottom panel did not round-trip");

        /* Stack tab: comes back as a tab at the same index, first, middle and last position */
        EditorLayoutNode stacked = new SplitterNode(false, 0.5F, new StackNode(List.of("x", "y", "z"), "y"), leaf("o"));

        for (String id : List.of("x", "y", "z"))
        {
            PanelPlacement tab = PanelPlacement.describe(stacked, id);

            require(tab != null && tab.getEdge() == PanelPlacement.EDGE_STACK, "Tab was not recorded as a stack member: " + id);

            EditorLayoutNode restored = PanelPlacement.apply(EditorLayoutNode.copyWithRemovedPanel(stacked, id), id, tab, "o");

            require(PanelPlacement.leafIds(restored).equals(PanelPlacement.leafIds(stacked)),
                "Tab order changed for " + id + ": " + PanelPlacement.leafIds(restored));
        }

        /* Anchors gone: deterministic fallback below the fallback anchor, then below the first panel */
        EditorLayoutNode edited = new SplitterNode(false, 0.5F, leaf("m"), leaf("replaysList"));
        EditorLayoutNode fallback = PanelPlacement.apply(edited, "replayProps",
            new PanelPlacement(List.of("ghost"), EditorLayoutNode.EDGE_TOP, 0.4F, false), "replaysList");

        require(PanelPlacement.leafIds(fallback).equals(List.of("m", "replaysList", "replayProps")),
            "Fallback below the list failed: " + PanelPlacement.leafIds(fallback));

        EditorLayoutNode firstPanel = PanelPlacement.apply(edited, "replayProps", null, "alsoMissing");

        require(PanelPlacement.leafIds(firstPanel).equals(List.of("m", "replayProps", "replaysList")),
            "Fallback below the first panel failed: " + PanelPlacement.leafIds(firstPanel));
        requireSame(leaf("only"), PanelPlacement.apply(null, "only", null, null), "Empty layout did not become a single panel");

        /* User rearranged while the panel was out: neighbours survive, so it still lands beside them */
        EditorLayoutNode rearranged = new SplitterNode(true, 0.4F,
            new SplitterNode(false, 0.5F, leaf("preview"), leaf("replaysList")), leaf("main"));
        EditorLayoutNode back = PanelPlacement.apply(rearranged, "replayProps", props, "replaysList");

        require(PanelPlacement.leafIds(back).equals(List.of("preview", "replayProps", "replaysList", "main")),
            "Restore after edits lost its anchor: " + PanelPlacement.leafIds(back));

        /* Lone panel has no neighbour to remember */
        require(PanelPlacement.describe(leaf("solo"), "solo") == null, "A lone panel has no placement");
        require(PanelPlacement.describe(film, "missing") == null, "A missing panel has no placement");

        /* Serialization round-trip and malformed data */
        PanelPlacement read = PanelPlacement.fromData(props.toData());

        require(read != null && read.getEdge() == props.getEdge() && read.getRatio() == props.getRatio()
            && read.getAnchorIds().equals(props.getAnchorIds()), "Placement did not survive serialization");
        require(PanelPlacement.fromData(null) == null, "Null data produced a placement");
        require(PanelPlacement.fromData(new MapType()) == null, "Empty data produced a placement");

        /* Persistence through the layout value */
        ValueEditorLayout layout = new ValueEditorLayout("layout");

        layout.setPlacement(ValueEditorLayout.FILM, "replayProps", props);

        ValueEditorLayout loaded = new ValueEditorLayout("layout");

        loaded.fromData(layout.toData());

        PanelPlacement stored = loaded.getPlacement(ValueEditorLayout.FILM, "replayProps");

        require(stored != null && stored.getAnchorIds().equals(props.getAnchorIds()) && stored.getEdge() == props.getEdge(),
            "Placement was not persisted");
        require(loaded.getPlacement(ValueEditorLayout.PARTICLE, "replayProps") == null, "Placement leaked across layouts");

        loaded.setPlacement(ValueEditorLayout.FILM, "replayProps", null);
        require(loaded.getPlacement(ValueEditorLayout.FILM, "replayProps") == null, "Placement was not forgotten");

        System.out.println("PASS: panel placement round-trips, falls back, and persists");
    }
}
