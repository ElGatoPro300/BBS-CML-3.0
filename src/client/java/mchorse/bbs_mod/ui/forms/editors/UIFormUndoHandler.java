package mchorse.bbs_mod.ui.forms.editors;

import mchorse.bbs_mod.collab.film.RemoteSyncGuard;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.film.utils.undo.ValueChangeUndo;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.utils.Timer;
import mchorse.bbs_mod.utils.keyframes.KeyframeChangeLocator;
import mchorse.bbs_mod.utils.undo.CompoundUndo;
import mchorse.bbs_mod.utils.undo.IUndo;
import mchorse.bbs_mod.utils.undo.UndoManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class UIFormUndoHandler
{
    protected UndoManager<ValueGroup> undoManager;

    protected Map<BaseValue, BaseType> cachedValues = new HashMap<>();
    protected boolean cacheMarkLastUndoNoMerging;
    private int applyingUndo;
    protected MapType uiData;

    protected Timer undoTimer = new Timer(1000);

    protected UIElement uiElement;

    /**
     * Remove any child tree entries if one of the parents is present already.
     * For example, let's say the undo submitted at the same time:
     *
     * - film.clips
     * - film.clips.0
     * - film.clips.0.duration
     *
     * There is no point in caching .0 and .0.duration since films .clips will get
     * cached anyway. Therefore, it's smart to eliminate those from the cache, and
     * submit only films.clips.
     */
    public static void reduceUndoRedundancy(Map<BaseValue, BaseType> cachedValues)
    {
        Iterator<BaseValue> it = cachedValues.keySet().iterator();

        while (it.hasNext())
        {
            BaseValue value = it.next().getParent();
            boolean remove = false;

            while (value != null)
            {
                if (cachedValues.containsKey(value))
                {
                    remove = true;

                    break;
                }

                value = value.getParent();
            }

            if (remove)
            {
                it.remove();
            }
        }
    }

    public UIFormUndoHandler(UIElement uiElement)
    {
        this.uiElement = uiElement;

        this.reset();
    }

    /** @return whether an undo or a redo is putting the editors back as they were: the picks it makes are not the user choosing something */
    public boolean isApplyingUndo()
    {
        return this.applyingUndo > 0;
    }

    public UndoManager<ValueGroup> getUndoManager()
    {
        return this.undoManager;
    }

    public void reset()
    {
        this.undoManager = new UndoManager<>(100);
        this.undoManager.setCallback(this::handleUndos);
    }

    /**
     * Handle undo/redo. This method primarily updates the UI state, according to
     * the undo/redo changes were done.
     */
    private void handleUndos(IUndo<ValueGroup> undo, boolean redo)
    {
        IUndo<ValueGroup> anotherUndo = undo;

        if (anotherUndo instanceof CompoundUndo)
        {
            anotherUndo = ((CompoundUndo<ValueGroup>) anotherUndo).getFirst(ValueChangeUndo.class);
        }

        if (anotherUndo instanceof ValueChangeUndo)
        {
            ValueChangeUndo change = (ValueChangeUndo) anotherUndo;

            UIElement root = this.uiElement.getRoot();
            MapType uiData = change.getUIData(redo);

            this.applyingUndo += 1;

            try
            {
                root.applyAllUndoData(uiData);
            }
            finally
            {
                this.applyingUndo -= 1;
            }

            /* The undo can rebuild a keyframe editor (the channels of a replay) after it got its data: the editors that are there a frame later get it again */
            if (root.getContext() != null)
            {
                KeyframeChangeLocator.Change moved = this.findKeyframeChange(undo, redo);

                root.getContext().defer(() ->
                {
                    this.applyingUndo += 1;

                    try
                    {
                        root.applyAllUndoData(uiData, UIKeyframeEditor.class);
                    }
                    finally
                    {
                        this.applyingUndo -= 1;
                    }

                    if (moved != null)
                    {
                        /* The selection of the moment of the edit can be empty: the keyframe that the undo changed is the one to bring into view */
                        root.visitChildren(UIKeyframeEditor.class, true, (editor) -> editor.view.revealChange(moved.channel(), moved.tick()));
                    }
                });
            }
        }

        this.undoApplied(undo, redo);
    }

    private KeyframeChangeLocator.Change findKeyframeChange(IUndo<ValueGroup> undo, boolean redo)
    {
        List<IUndo<ValueGroup>> changes = undo instanceof CompoundUndo<ValueGroup> compound ? compound.getUndos() : List.of(undo);

        for (IUndo<ValueGroup> item : changes)
        {
            if (item instanceof ValueChangeUndo change)
            {
                BaseType result = redo ? change.newValue : change.oldValue;
                BaseType other = redo ? change.oldValue : change.newValue;
                KeyframeChangeLocator.Change found = KeyframeChangeLocator.find(change.getName(), result, other);

                if (found != null)
                {
                    return found;
                }
            }
        }

        return null;
    }

    /**
     * Called once an undo or a redo has changed the values. It does not pass through the value listeners, so whoever has to tell somebody else about
     * the change (the server, a collaborator) does it here.
     */
    protected void undoApplied(IUndo<ValueGroup> undo, boolean redo)
    {}

    public void handlePreValues(BaseValue baseValue, int flag)
    {
        if (RemoteSyncGuard.isApplyingRemoteSync())
        {
            return;
        }

        if (this.uiData == null && this.uiElement.getRoot() != null)
        {
            this.uiData = this.uiElement.getRoot().collectAllUndoData();
        }

        if (!this.cachedValues.containsKey(baseValue))
        {
            this.cachedValues.put(baseValue, baseValue.toData());
        }

        if ((flag & IValueListener.FLAG_UNMERGEABLE) != 0)
        {
            this.cacheMarkLastUndoNoMerging = true;
        }
    }

    /**
     * Next {@link #submitUndo()} will mark the created undo as unmergeable
     * (discrete step in history).
     */
    public void markNextUndoUnmergeable()
    {
        this.cacheMarkLastUndoNoMerging = true;
    }

    public void submitUndo()
    {
        this.handleTimers();

        if (this.cachedValues.isEmpty())
        {
            return;
        }

        reduceUndoRedundancy(this.cachedValues);

        List<ValueChangeUndo> changeUndos = new ArrayList<>();

        for (Map.Entry<BaseValue, BaseType> entry : this.cachedValues.entrySet())
        {
            BaseValue value = entry.getKey();
            BaseType after = value.toData();

            if (Objects.equals(after, entry.getValue()))
            {
                continue;
            }

            ValueChangeUndo undo = new ValueChangeUndo(value.getPath(), entry.getValue(), after);

            undo.cacheAfter(this.uiElement);
            undo.cacheBefore(this.uiData);
            changeUndos.add(undo);

            this.handleValue(value);
        }

        if (changeUndos.size() == 1)
        {
            this.undoManager.pushUndo(changeUndos.get(0));
        }
        else if (!changeUndos.isEmpty())
        {
            this.undoManager.pushUndo(new CompoundUndo<>(changeUndos.toArray(new IUndo[0])));
        }

        this.cachedValues.clear();
        this.uiData = null;

        this.undoTimer.mark();

        if (this.cacheMarkLastUndoNoMerging)
        {
            this.cacheMarkLastUndoNoMerging = false;

            this.undoManager.markLastUndoNoMerging();
        }
    }

    protected void handleValue(BaseValue value)
    {}

    public void flushBeforeRemoteSync()
    {
        this.handleTimers();
    }

    protected void handleTimers()
    {
        if (this.undoTimer.checkReset())
        {
            this.undoManager.markLastUndoNoMerging();
        }
    }
}
