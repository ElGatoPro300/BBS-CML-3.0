package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Ordered Replay/Properties binding list for the modifier inspector.
 * Structural edits go through {@link mchorse.bbs_mod.modifiers.model.ModifierReplayBindings}
 * ({@code preNotify}) so film/form undo sees one step when
 * {@link #markUndoUnmergeable} runs first.
 */
public class UIModifierReplayBindingsSection extends UIElement
{
    private Modifier modifier;
    private Form form;
    private Supplier<Clips> cameraClips;
    private ModifierAnimatableSink animatableSink;
    private Runnable markUndoUnmergeable;
    /**
     * When true (multi-track package inspector), binding UISections start collapsed
     * unless editorLayout already has a saved expand state for that section.
     */
    private boolean sectionsDefaultCollapsed;
    private final List<UIModifierReplayBindingRow> rows = new ArrayList<>();

    public UIModifierReplayBindingsSection()
    {
        this.column(4).vertical().stretch();
    }

    public void setMarkUndoUnmergeable(Runnable markUndoUnmergeable)
    {
        this.markUndoUnmergeable = markUndoUnmergeable;
    }

    public void setCameraClips(Supplier<Clips> cameraClips)
    {
        this.cameraClips = cameraClips;
    }

    public void bind(Modifier modifier, Form form)
    {
        this.bind(modifier, form, null, false);
    }

    public void bind(Modifier modifier, Form form, ModifierAnimatableSink sink)
    {
        this.bind(modifier, form, sink, false);
    }

    public void bind(
        Modifier modifier,
        Form form,
        ModifierAnimatableSink sink,
        boolean sectionsDefaultCollapsed
    )
    {
        this.modifier = modifier;
        this.form = form;
        this.animatableSink = sink;
        this.sectionsDefaultCollapsed = sectionsDefaultCollapsed;
        this.rebuild();
    }

    public void clearBindings()
    {
        this.modifier = null;
        this.form = null;
        this.animatableSink = null;
        this.sectionsDefaultCollapsed = false;
        this.rows.clear();
        this.removeAll();
        this.relayoutAncestors();
    }

    /**
     * Re-read Phase / weight / toggle chrome from the sink after undo or
     * playhead moves. Remounts rows; section stateIds keep expand.
     */
    public void resyncFromSink()
    {
        if (this.modifier == null
            || !this.modifier.targetFilter.getScope().isChannelOverlay())
        {
            return;
        }

        this.rebuild();
    }

    public void rebuild()
    {
        this.rows.clear();
        this.removeAll();

        if (this.modifier == null
            || !this.modifier.targetFilter.getScope().isChannelOverlay())
        {
            this.relayoutAncestors();

            return;
        }

        this.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_BINDINGS));

        List<ModifierReplayBinding> bindings = this.modifier.replayBindings.getAllTyped();

        for (int i = 0; i < bindings.size(); i++)
        {
            ModifierReplayBinding binding = bindings.get(i);
            int index = i;
            UIModifierReplayBindingRow row = new UIModifierReplayBindingRow(
                binding,
                this.form,
                this.cameraClips,
                this.modifier.instanceId.get(),
                this.animatableSink,
                () -> this.markUndo(),
                () -> this.removeAt(index),
                () -> this.move(index, index - 1),
                () -> this.move(index, index + 1)
            );

            row.setMoveEnabled(index > 0, index < bindings.size() - 1);

            if (this.sectionsDefaultCollapsed)
            {
                /* Fallback only — restoreExpandedState still honors saved layout. */
                row.fallbackExpanded(false);
            }

            this.rows.add(row);
            this.add(row);
        }

        this.relayoutAncestors();
    }

    /**
     * Side-panel scroll size only updates when the {@link mchorse.bbs_mod.ui.framework.elements.UIScrollView}
     * column re-applies — resize this section alone leaves a stale empty band.
     */
    private void relayoutAncestors()
    {
        UIElement node = this;
        int depth = 0;

        while (node != null && depth < 8)
        {
            node.resize();
            node = node.getParent();
            depth += 1;
        }
    }

    private void markUndo()
    {
        if (this.markUndoUnmergeable != null)
        {
            this.markUndoUnmergeable.run();
        }
    }

    private void removeAt(int index)
    {
        if (this.modifier == null)
        {
            return;
        }

        List<ModifierReplayBinding> bindings = this.modifier.replayBindings.getAllTyped();

        if (index < 0 || index >= bindings.size())
        {
            return;
        }

        ModifierReplayBinding removed = bindings.get(index);
        String bindingId = removed.bindingId.get();

        this.markUndo();

        if (this.animatableSink != null && this.animatableSink.getMaps() != null
            && bindingId != null && !bindingId.isEmpty())
        {
            this.animatableSink.getMaps().removeChannelsForReplayBinding(
                this.modifier.instanceId.get(), bindingId
            );
        }

        this.modifier.replayBindings.removeBinding(removed);
        this.rebuild();
    }

    private void move(int from, int to)
    {
        if (this.modifier == null)
        {
            return;
        }

        List<ModifierReplayBinding> bindings = this.modifier.replayBindings.getAllTyped();

        if (from < 0 || to < 0 || from >= bindings.size() || to >= bindings.size())
        {
            return;
        }

        this.markUndo();
        this.modifier.replayBindings.moveBinding(from, to);
        this.rebuild();
    }
}
