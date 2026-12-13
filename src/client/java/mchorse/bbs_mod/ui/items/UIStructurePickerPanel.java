package mchorse.bbs_mod.ui.items;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.structurepicker.StructurePickerActions;
import mchorse.bbs_mod.client.structurepicker.StructurePickerClient;
import mchorse.bbs_mod.client.structurepicker.StructurePickerHistory;
import mchorse.bbs_mod.client.structurepicker.StructurePickerSession;
import mchorse.bbs_mod.client.structurepicker.StructurePickerSession.Tool;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

/** The panel of the structure picker: the tool, how regions are drawn, what to do with the selection, and how far it reaches. */
public class UIStructurePickerPanel extends UIOverlayPanel
{
    private static boolean opened;

    private final StructurePickerSession session = StructurePickerClient.get().getSession();
    private final StructurePickerActions actions = StructurePickerClient.get().getActions();
    private final StructurePickerHistory history = StructurePickerClient.get().getHistory();

    private final UIButton boxTool;
    private final UIButton blockTool;
    private final UIButton modelBlock;
    private final UIButton importFilm;
    private final UIButton deleteRegions;
    private final UIButton clearAll;
    private final UIButton breakBlocks;
    private final UIIcon undo;
    private final UIIcon redo;

    public static boolean isOpened()
    {
        return opened;
    }

    public static void open()
    {
        if (!opened)
        {
            UIStructurePickerPanel panel = new UIStructurePickerPanel();

            opened = true;
            panel.onClose((event) -> opened = false);
            UIInGameOverlay.open(panel, 240, 330);
        }
    }

    public UIStructurePickerPanel()
    {
        super(UIKeys.STRUCTURE_PICKER_CONFIRM_TITLE);

        this.boxTool = new UIButton(UIKeys.STRUCTURE_PICKER_MODE_CUBE, (b) -> this.pickTool(Tool.BOX));
        this.blockTool = new UIButton(UIKeys.STRUCTURE_PICKER_MODE_BLOCK, (b) -> this.pickTool(Tool.BLOCK));

        this.undo = new UIIcon(Icons.UNDO, (b) ->
        {
            this.history.undo();
            this.updateButtons();
        });
        this.undo.tooltip(UIKeys.MENU_UNDO, Direction.BOTTOM);
        this.redo = new UIIcon(Icons.REDO, (b) ->
        {
            this.history.redo();
            this.updateButtons();
        });
        this.redo.tooltip(UIKeys.MENU_REDO, Direction.BOTTOM);

        UIToggle subtract = new UIToggle(UIKeys.STRUCTURE_PICKER_SUBTRACT_SELECTION, this.session.isSubtract(), (b) -> this.session.setSubtract(b.getValue()));
        UICirculate scope = new UICirculate((b) ->
        {
            this.session.setApplyToSelectedOnly(b.getValue() == 0);
            this.updateButtons();
        });

        scope.addLabel(UIKeys.STRUCTURE_PICKER_APPLY_SELECTED);
        scope.addLabel(UIKeys.STRUCTURE_PICKER_APPLY_ALL);
        scope.setValue(this.session.isApplyToSelectedOnly() ? 0 : 1);

        this.modelBlock = new UIButton(UIKeys.STRUCTURE_PICKER_MAKE_MODEL_BLOCK, (b) -> this.run(this.actions::importToModelBlock));
        this.importFilm = new UIButton(UIKeys.STRUCTURE_PICKER_IMPORT_FILM, (b) -> this.run(this.actions::importToFilm));
        this.deleteRegions = new UIButton(UIKeys.STRUCTURE_PICKER_DELETE_REGIONS, (b) ->
        {
            this.session.deleteSelected();
            this.updateButtons();
        });
        this.clearAll = new UIButton(UIKeys.STRUCTURE_PICKER_REMOVE_SELECTION, (b) -> this.confirm(UIKeys.STRUCTURE_PICKER_REMOVE_SELECTION, UIKeys.STRUCTURE_PICKER_REMOVE_CONFIRM, false, this.session::removeTargets));
        this.breakBlocks = new UIButton(UIKeys.STRUCTURE_PICKER_BREAK_SELECTION, (b) -> this.confirm(UIKeys.STRUCTURE_PICKER_BREAK_SELECTION, UIKeys.STRUCTURE_PICKER_BREAK_CONFIRM, true, this.actions::breakSelection));
        this.importFilm.tooltip(UIKeys.STRUCTURE_PICKER_IMPORT_FILM_DISABLED);

        UITrackpad reach = new UITrackpad((v) -> BBSSettings.structurePickerReach.set(v.intValue()));
        UITrackpad reachExtended = new UITrackpad((v) -> BBSSettings.structurePickerReachExtended.set(v.intValue()));

        reach.integer().limit(1, 300).setValue(BBSSettings.structurePickerReach.get());
        reach.tooltip(UIKeys.STRUCTURE_PICKER_REACH);
        reachExtended.integer().limit(1, 300).setValue(BBSSettings.structurePickerReachExtended.get());
        reachExtended.tooltip(UIKeys.STRUCTURE_PICKER_REACH_EXTENDED);

        this.content.column(5).vertical().stretch().padding(8);
        this.content.add(UI.row(this.boxTool, this.blockTool, this.undo, this.redo), subtract, scope, this.modelBlock, this.importFilm, this.deleteRegions, this.clearAll, this.breakBlocks,
            UI.label(UIKeys.STRUCTURE_PICKER_REACH), reach, UI.label(UIKeys.STRUCTURE_PICKER_REACH_EXTENDED), reachExtended);
        this.updateButtons();
    }

    private void pickTool(Tool tool)
    {
        this.session.setTool(tool);
        this.updateButtons();
    }

    private void updateButtons()
    {
        boolean apply = this.session.canApply();

        this.undo.setEnabled(this.history.canUndo());
        this.redo.setEnabled(this.history.canRedo());

        this.boxTool.color(this.session.getTool() == Tool.BOX ? Colors.ACTIVE : Colors.GRAY);
        this.blockTool.color(this.session.getTool() == Tool.BLOCK ? Colors.ACTIVE : Colors.GRAY);
        this.modelBlock.setEnabled(apply);
        this.importFilm.setEnabled(apply && StructurePickerActions.canImportToFilm());
        this.deleteRegions.setEnabled(this.session.hasSelection());
        this.clearAll.setEnabled(apply);
        this.breakBlocks.setEnabled(apply);
    }

    /** The actions read the world of the integrated server, so on a server they say they cannot. */
    private void run(Runnable action)
    {
        if (!StructurePickerActions.isAvailable())
        {
            this.getContext().notifyError(UIKeys.STRUCTURE_PICKER_SINGLEPLAYER_ONLY);

            return;
        }

        action.run();
    }

    /** Asks before doing it, unless Shift is held; an action on the world needs the integrated server. */
    private void confirm(IKey title, IKey message, boolean needsServer, Runnable action)
    {
        Runnable done = () ->
        {
            if (needsServer && !StructurePickerActions.isAvailable())
            {
                this.getContext().notifyError(UIKeys.STRUCTURE_PICKER_SINGLEPLAYER_ONLY);

                return;
            }

            action.run();
            this.close();
        };

        if (Window.isShiftPressed())
        {
            done.run();

            return;
        }

        UIOverlay.addOverlay(this.getContext(), new UIConfirmOverlayPanel(title, message, (confirmed) ->
        {
            if (confirmed)
            {
                done.run();
            }
        }));
    }
}
