package mchorse.bbs_mod.ui.film.toolbar.sections;

import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarItem;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarSection;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.function.BooleanSupplier;

/** Undo and redo of the film editor. */
public final class HistorySection
{
    private HistorySection()
    {}

    public static ToolbarSection history(UIFilmPanel panel)
    {
        BooleanSupplier loaded = () -> panel.getData() != null;

        return new ToolbarSection(UIKeys.TIMELINE_TOOLBAR_HISTORY, Icons.UNDO).add(
            ToolbarItem.action(Keys.UNDO.label, panel::undo).icon(Icons.UNDO).shortcut(Keys.UNDO).enabledIf(loaded),
            ToolbarItem.action(Keys.REDO.label, panel::redo).icon(Icons.REDO).shortcut(Keys.REDO).enabledIf(loaded)
        );
    }
}
