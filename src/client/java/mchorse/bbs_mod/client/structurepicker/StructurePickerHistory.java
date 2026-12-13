package mchorse.bbs_mod.client.structurepicker;

import java.util.ArrayDeque;
import java.util.Deque;

/** What the structure picker can undo and redo: changes to the regions and to the world, in the order they were made. */
public class StructurePickerHistory
{
    private static final int MAX_ENTRIES = 32;

    private final Deque<Entry> undoStack = new ArrayDeque<>();
    private final Deque<Entry> redoStack = new ArrayDeque<>();

    public interface Entry
    {
        void undo();

        void redo();
    }

    public void push(Entry entry)
    {
        this.undoStack.addLast(entry);
        this.redoStack.clear();

        while (this.undoStack.size() > MAX_ENTRIES)
        {
            this.undoStack.removeFirst();
        }
    }

    public boolean canUndo()
    {
        return !this.undoStack.isEmpty();
    }

    public boolean canRedo()
    {
        return !this.redoStack.isEmpty();
    }

    public boolean undo()
    {
        if (this.undoStack.isEmpty())
        {
            return false;
        }

        Entry entry = this.undoStack.removeLast();

        entry.undo();
        this.redoStack.addLast(entry);

        return true;
    }

    public boolean redo()
    {
        if (this.redoStack.isEmpty())
        {
            return false;
        }

        Entry entry = this.redoStack.removeLast();

        entry.redo();
        this.undoStack.addLast(entry);

        return true;
    }

    public void clear()
    {
        this.undoStack.clear();
        this.redoStack.clear();
    }
}
