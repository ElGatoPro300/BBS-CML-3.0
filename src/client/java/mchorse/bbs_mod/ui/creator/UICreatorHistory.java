package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.List;

/**
 * UICreatorHistory — Undo and redo snapshot manager for UICreator.
 *
 * <p>Maintains serialized MapType snapshots to provide immutable Ctrl+Z / Ctrl+Y history navigation.</p>
 */
public class UICreatorHistory
{
    private final List<MapType> undoStack = new ArrayList<>();
    private final List<MapType> redoStack = new ArrayList<>();
    private final int maxHistory;

    public UICreatorHistory()
    {
        this(30);
    }

    public UICreatorHistory(int maxHistory)
    {
        this.maxHistory = Math.max(5, maxHistory);
    }

    public void push(MapType state)
    {
        if (state == null)
        {
            return;
        }

        this.redoStack.clear();

        if (this.undoStack.size() >= this.maxHistory)
        {
            this.undoStack.remove(0);
        }

        this.undoStack.add(state);
    }

    public boolean canUndo()
    {
        return !this.undoStack.isEmpty();
    }

    public boolean canRedo()
    {
        return !this.redoStack.isEmpty();
    }

    public MapType undo(MapType currentState)
    {
        if (!this.canUndo())
        {
            return null;
        }

        if (currentState != null)
        {
            this.redoStack.add(currentState);
        }

        return this.undoStack.remove(this.undoStack.size() - 1);
    }

    public MapType redo(MapType currentState)
    {
        if (!this.canRedo())
        {
            return null;
        }

        if (currentState != null)
        {
            this.undoStack.add(currentState);
        }

        return this.redoStack.remove(this.redoStack.size() - 1);
    }

    public void clear()
    {
        this.undoStack.clear();
        this.redoStack.clear();
    }
}
