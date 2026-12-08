package mchorse.bbs_mod.ui.film.toolbar.sections;

import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarItem;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarSection;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.function.BooleanSupplier;

/** Undo and redo of the editor that owns the timeline. */
public final class HistorySection
{
    private HistorySection()
    {}

    public static ToolbarSection history(UIFilmPanel panel)
    {
        return history(panel::undo, panel::redo, () -> panel.getData() != null);
    }

    public static ToolbarSection history(Runnable undo, Runnable redo, BooleanSupplier available)
    {
        return new ToolbarSection(UIKeys.TIMELINE_TOOLBAR_HISTORY, Icons.UNDO).add(
            ToolbarItem.action(Keys.UNDO.label, undo).icon(Icons.UNDO).shortcut(Keys.UNDO).enabledIf(available),
            ToolbarItem.action(Keys.REDO.label, redo).icon(Icons.REDO).shortcut(Keys.REDO).enabledIf(available)
        );
    }
}
