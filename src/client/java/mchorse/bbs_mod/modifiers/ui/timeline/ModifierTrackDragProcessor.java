package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

/**
 * Zero-UI stack reorder math for modifier timeline drag handles.
 */
public final class ModifierTrackDragProcessor
{
    private String draggingId = "";
    private int fromIndex = -1;
    private int toIndex = -1;
    private int startY;
    private int listOriginY;

    public void begin(ModifierStack stack, String instanceId, int mouseY, int listOriginY)
    {
        if (stack == null || instanceId == null || instanceId.isEmpty())
        {
            this.clear();

            return;
        }

        int index = this.indexOf(stack, instanceId);

        if (index < 0)
        {
            this.clear();

            return;
        }

        this.draggingId = instanceId;
        this.fromIndex = index;
        this.toIndex = index;
        this.startY = mouseY;
        this.listOriginY = listOriginY;
    }

    public void update(ModifierStack stack, int mouseY, double trackHeight)
    {
        if (!this.isDragging() || stack == null || trackHeight <= 0D)
        {
            return;
        }

        int size = stack.size();

        if (size <= 0)
        {
            return;
        }

        int relative = mouseY - this.listOriginY;
        int index = (int) Math.floor(relative / trackHeight);

        if (index < 0)
        {
            index = 0;
        }
        else if (index >= size)
        {
            index = size - 1;
        }

        this.toIndex = index;
    }

    public boolean commit(ModifierStack stack)
    {
        if (!this.isDragging() || stack == null)
        {
            this.clear();

            return false;
        }

        int from = this.fromIndex;
        int to = this.toIndex;

        this.clear();

        if (from == to)
        {
            return false;
        }

        stack.moveModifier(from, to);

        return true;
    }

    public void clear()
    {
        this.draggingId = "";
        this.fromIndex = -1;
        this.toIndex = -1;
    }

    public boolean isDragging()
    {
        return !this.draggingId.isEmpty();
    }

    public String getDraggingId()
    {
        return this.draggingId;
    }

    public int getHighlightIndex()
    {
        return this.isDragging() ? this.toIndex : -1;
    }

    private int indexOf(ModifierStack stack, String instanceId)
    {
        int i = 0;

        for (Modifier modifier : stack.getAllTyped())
        {
            if (instanceId.equals(modifier.instanceId.get()))
            {
                return i;
            }

            i++;
        }

        return -1;
    }
}
