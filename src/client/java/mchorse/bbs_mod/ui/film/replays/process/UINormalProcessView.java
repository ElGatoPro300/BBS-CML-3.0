package mchorse.bbs_mod.ui.film.replays.process;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UILabelList;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

class UINormalProcessView extends UIElement
{
    private final ProcessReplaysHost host;

    private final UILabelList<NormalOperation> operations;

    final UITrackpad randomMin;
    final UITrackpad randomMax;
    final UITrackpad lineOffset;
    final UITrackpad size;
    final UITrackpad shift;
    private final UIToggle fill;
    private final UIButton lookAtTarget;

    private final UIElement params = new UIElement();
    private final UIText hint = new UIText(IKey.EMPTY).padding(0, 0).lineHeight(10);

    UINormalProcessView(ProcessReplaysHost host)
    {
        super();

        this.host = host;

        ProcessReplaysState state = ProcessReplaysState.INSTANCE;

        this.operations = new UILabelList<>((l) -> this.updateOperation())
        {
            @Override
            protected void renderElementPart(UIContext context, Label<NormalOperation> element, int i, int x, int y, boolean hover, boolean selected)
            {
                int h = this.scroll.scrollItemSize;
                Icon icon = element.value.icon;

                context.batcher.icon(icon, x + 3, y + (h - 16) / 2F);
                context.batcher.textShadow(element.title.get(), x + 22, y + (h - context.batcher.getFont().getHeight()) / 2, hover ? Colors.HIGHLIGHT : Colors.WHITE);
            }
        };
        this.operations.background();
        this.operations.scroll.scrollItemSize = UIConstants.CONTROL_HEIGHT;

        for (NormalOperation operation : NormalOperation.values())
        {
            this.operations.add(operation.title, operation);
        }

        this.randomMin = new UITrackpad();
        this.randomMin.limit(-10000, 10000, false);
        this.randomMin.setValue(state.randomMin);

        this.randomMax = new UITrackpad();
        this.randomMax.limit(-10000, 10000, false);
        this.randomMax.setValue(state.randomMax);

        this.lineOffset = new UITrackpad();
        this.lineOffset.limit(-10000, 10000, false);
        this.lineOffset.setValue(state.lineOffset);

        this.size = new UITrackpad();
        this.size.limit(0, 10000, false);
        this.size.setValue(state.size);

        this.shift = new UITrackpad();
        this.shift.limit(-10000, 10000, false);
        this.shift.setValue(state.shift);

        this.fill = new UIToggle(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_PARAM_FILL, state.fill, (b) -> state.fill = b.getValue());
        this.fill.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_PARAM_FILL_TOOLTIP);

        this.lookAtTarget = new UIButton(IKey.EMPTY, (b) -> this.openLookAtTargetMenu());
        this.lookAtTarget.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_PARAM_LOOK_AT_TARGET_TOOLTIP);

        int opsHeight = UIConstants.CONTROL_HEIGHT * NormalOperation.values().length;

        this.operations.relative(this).xy(0, 0).w(1F).h(opsHeight);
        this.params.relative(this.operations).y(1F, UIConstants.MARGIN * 2).w(1F).h(UIConstants.CONTROL_HEIGHT * 2 + UIConstants.MARGIN);
        this.hint.relative(this.params).y(1F, UIConstants.MARGIN).w(1F);

        this.add(this.operations, this.params, this.hint);

        this.operations.setCurrentValue(state.operation);
        this.updateOperation();
    }

    private void updateOperation()
    {
        NormalOperation operation = null;
        Label<NormalOperation> operationLabel = this.operations.getCurrentFirst();

        if (operationLabel != null)
        {
            operation = operationLabel.value;
        }

        this.params.removeAll();
        int rows = 0;

        if (operation == NormalOperation.RANDOM)
        {
            UILabel minLabel = this.paramLabel(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_PARAM_MIN, 36);
            UILabel maxLabel = this.paramLabel(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_PARAM_MAX, 36);
            UIElement row = UI.row(minLabel, this.randomMin, maxLabel, this.randomMax);
            row.relative(this.params).w(1F).h(UIConstants.CONTROL_HEIGHT).resize();
            this.params.add(row);
            rows = 1;
            this.hint.text(operation.hint);
        }
        else if (operation == NormalOperation.LINE)
        {
            UILabel offsetLabel = this.paramLabel(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_PARAM_OFFSET, 56);
            UIElement row = UI.row(offsetLabel, this.lineOffset);
            row.relative(this.params).w(1F).h(UIConstants.CONTROL_HEIGHT).resize();
            this.params.add(row);
            rows = 1;
            this.hint.text(operation.hint);
        }
        else if (operation == NormalOperation.SQUARE || operation == NormalOperation.SQUARE_OUTLINE)
        {
            UILabel sizeLabel = this.paramLabel(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_PARAM_SIZE, 56);
            UIElement row1 = UI.row(sizeLabel, this.size);
            row1.relative(this.params).w(1F).h(UIConstants.CONTROL_HEIGHT).resize();
            this.params.add(row1);
            rows = 1;
            this.hint.text(operation.hint);
        }
        else if (operation == NormalOperation.CUBE || operation == NormalOperation.SPHERE)
        {
            UILabel sizeLabel = this.paramLabel(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_PARAM_SIZE, 56);
            UIElement row = UI.row(sizeLabel, this.size);
            row.relative(this.params).w(1F).h(UIConstants.CONTROL_HEIGHT).resize();
            this.params.add(row);
            rows = 1;
            this.hint.text(operation.hint);
        }
        else if (operation == NormalOperation.CIRCLE || operation == NormalOperation.CIRCLE_OUTLINE)
        {
            UILabel sizeLabel = this.paramLabel(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_PARAM_SIZE, 56);
            UIElement row = UI.row(sizeLabel, this.size);
            row.relative(this.params).w(1F).h(UIConstants.CONTROL_HEIGHT).resize();
            this.params.add(row);
            rows = 1;
            this.hint.text(operation.hint);
        }
        else if (operation == NormalOperation.FIT_HEIGHT)
        {
            this.hint.text(operation.hint);
        }
        else if (operation == NormalOperation.LOOK_AT)
        {
            UILabel targetLabel = this.paramLabel(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_PARAM_LOOK_AT_TARGET, 56);
            this.updateLookAtTargetLabel();
            UIElement row = UI.row(targetLabel, this.lookAtTarget);
            row.relative(this.params).w(1F).h(UIConstants.CONTROL_HEIGHT).resize();
            this.params.add(row);
            rows = 1;
            this.hint.text(operation.hint);
        }
        else if (operation == NormalOperation.SHIFT)
        {
            UILabel shiftLabel = this.paramLabel(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_PARAM_SHIFT, 56);
            UIElement row = UI.row(shiftLabel, this.shift);
            row.relative(this.params).w(1F).h(UIConstants.CONTROL_HEIGHT).resize();
            this.params.add(row);
            rows = 1;
            this.hint.text(operation.hint);
        }
        else
        {
            this.hint.text(IKey.EMPTY);
        }

        int y = UIConstants.CONTROL_HEIGHT + UIConstants.MARGIN;
        boolean showFill = operation == NormalOperation.CUBE || operation == NormalOperation.SPHERE;

        if (showFill)
        {
            this.fill.relative(this.params).x(0).y(y).w(1F).h(UIConstants.CONTROL_HEIGHT);
            this.params.add(this.fill);
            rows += 1;
        }

        int height = rows <= 0 ? 0 : rows * UIConstants.CONTROL_HEIGHT + (rows - 1) * UIConstants.MARGIN;
        this.params.h(height);
        this.resize();
    }

    NormalOperation getSelectedOperation()
    {
        Label<NormalOperation> operationLabel = this.operations.getCurrentFirst();

        return operationLabel == null ? null : operationLabel.value;
    }

    private void updateLookAtTargetLabel()
    {
        Film film = this.host.getFilm();

        if (film == null)
        {
            this.lookAtTarget.label = IKey.constant("-");
            return;
        }

        List<Replay> replays = film.replays.getList();
        int index = ProcessReplaysState.INSTANCE.lookAtTarget;

        if (index < 0 || index >= replays.size())
        {
            this.lookAtTarget.label = IKey.constant("-");
            return;
        }

        this.lookAtTarget.label = IKey.constant(replays.get(index).getName());
    }

    private void openLookAtTargetMenu()
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        Film film = this.host.getFilm();

        if (film == null)
        {
            return;
        }

        context.replaceContextMenu((manager) ->
        {
            manager.autoKeys();

            List<Replay> replays = film.replays.getList();

            for (int i = 0; i < replays.size(); i++)
            {
                int index = i;
                Replay replay = replays.get(i);
                manager.action(Icons.FILM, IKey.constant(replay.getName()), () ->
                {
                    ProcessReplaysState.INSTANCE.lookAtTarget = index;
                    this.updateLookAtTargetLabel();
                });
            }
        });
    }

    private UILabel paramLabel(IKey key, int width)
    {
        UILabel label = UI.label(key, UIConstants.CONTROL_HEIGHT);
        label.w(width);

        return label.labelAnchor(0F, 0.5F);
    }
}
