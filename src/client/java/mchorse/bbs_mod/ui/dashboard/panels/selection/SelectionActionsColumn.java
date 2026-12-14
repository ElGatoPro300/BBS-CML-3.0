package mchorse.bbs_mod.ui.dashboard.panels.selection;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.model.UIModelSettingsPanel;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.List;

/**
 * Builds the left actions column on the home selection card.
 */
public final class SelectionActionsColumn
{
    private SelectionActionsColumn()
    {}

    public static void mount(UIElement actions, Host host)
    {
        SelectionSection.SurfacePainter surface = host::paintSurface;
        SelectionSection.SeamX seam = () -> actions.area.ex();

        actions.add(new SelectionSection(UIKeys.SELECTION_ACTIONS, surface, seam));
        actions.add(new SelectionActionRow(Icons.FOLDER, UIKeys.SELECTION_OPEN,
            host.getDashboard()::openAsset, () -> true));
        actions.add(new SelectionActionRow(Icons.DUPE, UIKeys.GENERAL_DUPE, host::dupeSelected, host::canDupe));
        actions.add(new SelectionActionRow(Icons.EDIT, UIKeys.GENERAL_RENAME, host::renameSelected, host::canRename));
        actions.add(new SelectionActionRow(Icons.REMOVE, UIKeys.GENERAL_REMOVE, host::removeSelected, host::canRemove));

        actions.add(new SelectionSection(UIKeys.SELECTION_NEW, surface, seam).marginTop(SelectionLayout.HEADER_MARGIN));

        if (host.isUnified())
        {
            for (ContentType type : host.getTypes())
            {
                if (!type.canCreate())
                {
                    continue;
                }
                actions.add(new SelectionActionRow(host.getTypeIcon(type), host.getTypeLabel(type),
                    () -> host.addTyped(type), host::canCreate));

                /* Models are made here too; their settings and geometry are edited in the model editor. */
                if (type == ContentType.FILMS)
                {
                    actions.add(new SelectionActionRow(Icons.BLOCK, UIKeys.SELECTION_MODEL_EDITOR,
                        () -> UIModelSettingsPanel.openPicker(host.getDashboard()), () -> true));
                    actions.add(new SelectionActionRow(Icons.BLOCK, UIKeys.MODEL_BLOCKS_TITLE,
                        () -> host.openPanel(UIModelBlockPanel.class), () -> true));
                }
            }
        }
        else
        {
            actions.add(new SelectionActionRow(host.getFileIcon(), host.getHeaderTitle(), host::addData, host::canCreate));
        }
    }

    /**
     * Wiring surface for {@link #mount}: orchestrator supplies callbacks and flags.
     */
    public interface Host
    {
        UIDashboard getDashboard();

        boolean canDupe();

        boolean canRename();

        boolean canRemove();

        boolean canCreate();

        void dupeSelected();

        void renameSelected();

        void removeSelected();

        boolean isUnified();

        List<ContentType> getTypes();

        Icon getTypeIcon(ContentType type);

        IKey getTypeLabel(ContentType type);

        void addTyped(ContentType type);

        void openPanel(Class<? extends UIDashboardPanel> type);

        Icon getFileIcon();

        IKey getHeaderTitle();

        void addData();

        void paintSurface(UIContext context, int x1, int y1, int x2, int y2, int neutral);
    }
}
