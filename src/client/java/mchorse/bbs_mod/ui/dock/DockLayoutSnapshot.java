package mchorse.bbs_mod.ui.dock;

import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;

import java.util.Set;

/** One layout-undo step: stored tree plus hidden panel ids. */
final class DockLayoutSnapshot
{
    final EditorLayoutNode root;
    final Set<String> hidden;

    DockLayoutSnapshot(EditorLayoutNode root, Set<String> hidden)
    {
        this.root = root;
        this.hidden = hidden;
    }
}
