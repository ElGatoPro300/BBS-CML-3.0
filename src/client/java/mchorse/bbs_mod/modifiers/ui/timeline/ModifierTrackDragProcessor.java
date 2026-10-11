package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

import java.util.List;

/**
 * Zero-UI stack reorder math for modifier timeline drag handles.
 * Reorder stays within the owning stack (form or context).
 */
public final class ModifierTrackDragProcessor
{
    private String draggingId = "";
    private ModifierTrackOwnership ownership;
    private int fromLocal = -1;
    private int toLocal = -1;
    private int groupStart = 0;
    private int groupSize = 0;
    private int listOriginY;

    public void begin(ModifierTrackListModel model, String instanceId, int mouseY, int listOriginY)
    {
        if (model == null || instanceId == null || instanceId.isEmpty())
        {
            this.clear();

            return;
        }

        ModifierTrackOwnership ownership = model.ownershipOf(instanceId);
        ModifierStack stack = model.getStack(ownership);

        if (ownership == null || stack == null || stack.size() <= 1)
        {
            /* Nothing to reorder within a single-item owning stack (e.g. one
             * form + one film track — cross-stack order is fixed form-then-context). */
            this.clear();

            return;
        }

        int local = this.indexOf(stack, instanceId);

        if (local < 0)
        {
            this.clear();

            return;
        }

        this.draggingId = instanceId;
        this.ownership = ownership;
        this.fromLocal = local;
        this.toLocal = local;
        this.groupStart = ownership == ModifierTrackOwnership.FORM
            ? 0
            : this.size(model.getFormStack());
        this.groupSize = stack.size();
        this.listOriginY = listOriginY;
    }

    /**
     * @param topLevelHeights pixel height of each concat entry (compact sheet or
     *                        expanded group header+children), or {@code null} to
     *                        fall back to uniform {@code trackHeight} rows
     */
    public void update(int mouseY, double trackHeight, List<Integer> topLevelHeights)
    {
        if (!this.isDragging() || trackHeight <= 0D || this.groupSize <= 0)
        {
            return;
        }

        int relative = mouseY - this.listOriginY;
        int visual = this.visualIndexAt(relative, trackHeight, topLevelHeights);
        int local = visual - this.groupStart;

        if (local < 0)
        {
            local = 0;
        }
        else if (local >= this.groupSize)
        {
            local = this.groupSize - 1;
        }

        this.toLocal = local;
    }

    public boolean commit(ModifierTrackListModel model)
    {
        if (!this.isDragging() || model == null || this.ownership == null)
        {
            this.clear();

            return false;
        }

        ModifierStack stack = model.getStack(this.ownership);
        int from = this.fromLocal;
        int to = this.toLocal;

        this.clear();

        if (stack == null || from == to)
        {
            return false;
        }

        stack.moveModifier(from, to);

        return true;
    }

    public void clear()
    {
        this.draggingId = "";
        this.ownership = null;
        this.fromLocal = -1;
        this.toLocal = -1;
        this.groupStart = 0;
        this.groupSize = 0;
    }

    public boolean isDragging()
    {
        return !this.draggingId.isEmpty();
    }

    public String getDraggingId()
    {
        return this.draggingId;
    }

    /**
     * Visual (concatenated) highlight index, or -1.
     */
    public int getHighlightIndex()
    {
        return this.isDragging() ? this.groupStart + this.toLocal : -1;
    }

    private int visualIndexAt(int relative, double trackHeight, List<Integer> topLevelHeights)
    {
        if (topLevelHeights == null || topLevelHeights.isEmpty())
        {
            int visual = (int) Math.floor(relative / trackHeight);

            return Math.max(0, visual);
        }

        if (relative <= 0)
        {
            return 0;
        }

        int acc = 0;

        for (int i = 0; i < topLevelHeights.size(); i++)
        {
            int h = Math.max(1, topLevelHeights.get(i));

            if (relative < acc + h)
            {
                return i;
            }

            acc += h;
        }

        return topLevelHeights.size() - 1;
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

    private int size(ModifierStack stack)
    {
        return stack == null ? 0 : stack.size();
    }
}
