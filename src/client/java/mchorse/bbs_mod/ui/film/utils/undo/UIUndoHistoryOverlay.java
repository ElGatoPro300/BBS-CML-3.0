package mchorse.bbs_mod.ui.film.utils.undo;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.undo.IUndo;
import mchorse.bbs_mod.utils.undo.UndoManager;

import java.util.List;

/**
 * Film undo history overlay with step indicator, quick undo/redo/jump toolbar,
 * live search filtering, and visual distinction between applied and redoable steps.
 */
public class UIUndoHistoryOverlay extends UIOverlayPanel
{
    private static final int PADDING = 6;
    private static final int TOOLBAR_HEIGHT = 24;

    private final UIFilmPanel panel;
    private final UIUndoList<ValueGroup> list;
    private final UISearchList<IUndo<ValueGroup>> searchList;
    private final UILabel statusLabel;
    private final UILabel emptyLabel;
    private final UIIcon undoButton;
    private final UIIcon redoButton;
    private final UIIcon jumpStartButton;
    private final UIIcon jumpLatestButton;

    public UIUndoHistoryOverlay(UIFilmPanel panel)
    {
        super(UIKeys.FILM_HISTORY_TITLE);

        this.resizable(280, 220);

        this.panel = panel;

        UIElement toolbar = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0x55000000);
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);
                super.render(context);
            }
        };
        toolbar.relative(this.content).xy(PADDING, PADDING).w(1F, -PADDING * 2).h(TOOLBAR_HEIGHT);

        this.statusLabel = UI.label(IKey.EMPTY).labelAnchor(0F, 0.5F).color(Colors.WHITE);
        this.statusLabel.relative(toolbar).xy(8, 0).w(1F, -96).h(1F);

        this.undoButton = new UIIcon(Icons.UNDO, (b) -> this.stepTo(this.getUndoManager().getCurrentUndoIndex() - 1));
        this.undoButton.tooltip(UIKeys.MENU_UNDO, Direction.BOTTOM);
        this.undoButton.relative(toolbar).x(1F, -84).y(2).wh(20, 20);

        this.redoButton = new UIIcon(Icons.REDO, (b) -> this.stepTo(this.getUndoManager().getCurrentUndoIndex() + 1));
        this.redoButton.tooltip(UIKeys.MENU_REDO, Direction.BOTTOM);
        this.redoButton.relative(toolbar).x(1F, -63).y(2).wh(20, 20);

        this.jumpStartButton = new UIIcon(Icons.ARROW_UP, (b) -> this.stepTo(-1));
        this.jumpStartButton.tooltip(UIKeys.FILM_HISTORY_JUMP_START, Direction.BOTTOM);
        this.jumpStartButton.relative(toolbar).x(1F, -42).y(2).wh(20, 20);

        this.jumpLatestButton = new UIIcon(Icons.ARROW_DOWN, (b) -> this.stepTo(this.getUndoManager().getTotalUndos() - 1));
        this.jumpLatestButton.tooltip(UIKeys.FILM_HISTORY_JUMP_LATEST, Direction.BOTTOM);
        this.jumpLatestButton.relative(toolbar).x(1F, -21).y(2).wh(20, 20);

        toolbar.add(this.statusLabel, this.undoButton, this.redoButton, this.jumpStartButton, this.jumpLatestButton);

        this.list = new UIUndoList<>((selected) ->
        {
            if (selected != null && !selected.isEmpty())
            {
                int target = this.resolveIndex(selected.get(0));

                if (target >= 0)
                {
                    this.stepTo(target);
                }
            }
        });
        this.list.setActiveIndexSupplier(() -> this.getUndoManager().getCurrentUndoIndex());
        this.list.setIndexResolver(this::resolveIndex);
        this.list.setList(this.getUndoManager().getUndos());

        this.searchList = new UISearchList<>(this.list);
        this.searchList.label(UIKeys.GENERAL_SEARCH);
        this.searchList.relative(this.content).xy(PADDING, PADDING + TOOLBAR_HEIGHT + 6).w(1F, -PADDING * 2).h(1F, -(PADDING * 2 + TOOLBAR_HEIGHT + 6));

        this.emptyLabel = UI.label(UIKeys.FILM_HISTORY_EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.searchList.list).xy(6, 0).w(1F, -12).h(1F);

        this.content.add(toolbar, this.searchList, this.emptyLabel);
        this.syncState();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.searchList.search);
    }

    @Override
    public void render(UIContext context)
    {
        this.updateStatusAndControls();
        super.render(context);
    }

    private UndoManager<ValueGroup> getUndoManager()
    {
        return this.panel.getUndoHandler().getUndoManager();
    }

    private int resolveIndex(IUndo<ValueGroup> target)
    {
        List<IUndo<ValueGroup>> undos = this.getUndoManager().getUndos();

        for (int i = 0; i < undos.size(); i++)
        {
            if (undos.get(i) == target)
            {
                return i;
            }
        }

        return -1;
    }

    private void stepTo(int targetIndex)
    {
        UndoManager<ValueGroup> undoManager = this.getUndoManager();
        int total = undoManager.getTotalUndos();
        int clamped = Math.max(-1, Math.min(total - 1, targetIndex));

        if (undoManager.getCurrentUndoIndex() == clamped)
        {
            return;
        }

        while (undoManager.getCurrentUndoIndex() != clamped)
        {
            if (undoManager.getCurrentUndoIndex() > clamped)
            {
                undoManager.undo(this.panel.getData());
            }
            else
            {
                undoManager.redo(this.panel.getData());
            }
        }

        this.syncState();
        UIUtils.playClick();
    }

    private void syncState()
    {
        UndoManager<ValueGroup> undoManager = this.getUndoManager();
        IUndo<ValueGroup> current = undoManager.getCurrentUndo();

        if (current != null && this.list.getList().contains(current))
        {
            this.list.setCurrentScroll(current);
        }
        else
        {
            this.list.setIndex(-1);
        }

        this.updateStatusAndControls();
    }

    private void updateStatusAndControls()
    {
        UndoManager<ValueGroup> undoManager = this.getUndoManager();
        int total = undoManager.getTotalUndos();
        int current = undoManager.getCurrentUndoIndex();

        if (current < 0)
        {
            this.statusLabel.label = UIKeys.FILM_HISTORY_INITIAL.format(total);
        }
        else
        {
            this.statusLabel.label = UIKeys.FILM_HISTORY_STEP.format(current + 1, total);
        }

        this.undoButton.setEnabled(current >= 0);
        this.jumpStartButton.setEnabled(current >= 0);
        this.redoButton.setEnabled(current < total - 1);
        this.jumpLatestButton.setEnabled(current < total - 1);
        this.emptyLabel.setVisible(this.list.getList().isEmpty());
    }
}
