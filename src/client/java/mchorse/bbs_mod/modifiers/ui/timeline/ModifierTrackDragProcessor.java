package mchorse.bbs_mod.modifiers.ui.timeline;

import java.util.List;

/**
 * Zero-UI concat reorder for the modifiers timeline. The drop only reorders
 * the visual (evaluation-order) list: ownership never changes, context tracks
 * are re-anchored instead ({@link ModifierTrackListModel#moveVisual}); dropping
 * inside a region reorders that nested stack.
 */
public final class ModifierTrackDragProcessor
{
    private String draggingId = "";
    private int fromVisual = -1;
    private int toVisual = -1;
    private int totalSize = 0;
    private int listOriginY;
    /* Empty = concat form/context drag; otherwise the nested region being reordered. */
    private String regionPrefix = "";

    public void begin(ModifierTrackListModel model, String instanceId, int mouseY, int listOriginY)
    {
        if (model == null || instanceId == null || instanceId.isEmpty())
        {
            this.clear();

            return;
        }

        int total = model.entryCount();

        if (total <= 1)
        {
            this.clear();

            return;
        }

        int visual = model.visualIndexOf(instanceId);

        if (visual < 0)
        {
            this.clear();

            return;
        }

        this.draggingId = instanceId;
        this.regionPrefix = "";
        this.fromVisual = visual;
        this.toVisual = visual;
        this.totalSize = total;
        this.listOriginY = listOriginY;
    }

    /**
     * Starts a drag inside one nested region; the track cannot leave it.
     *
     * @param listOriginY y of the first track of the region
     */
    public void beginRegion(ModifierTrackListModel model, String prefix, String instanceId, int mouseY, int listOriginY)
    {
        this.clear();

        if (model == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        int total = model.regionSize(prefix);
        int index = model.indexInRegion(prefix, instanceId);

        if (total <= 1 || index < 0)
        {
            return;
        }

        this.draggingId = instanceId;
        this.regionPrefix = prefix;
        this.fromVisual = index;
        this.toVisual = index;
        this.totalSize = total;
        this.listOriginY = listOriginY;
    }

    public String getRegionPrefix()
    {
        return this.regionPrefix;
    }

    /**
     * @param topLevelHeights pixel height of each concat entry (compact sheet or
     *                        expanded group header+children), or {@code null} to
     *                        fall back to uniform {@code trackHeight} rows
     */
    public void update(int mouseY, double trackHeight, List<Integer> topLevelHeights)
    {
        if (!this.isDragging() || trackHeight <= 0D || this.totalSize <= 0)
        {
            return;
        }

        int relative = mouseY - this.listOriginY;
        int visual = this.visualIndexAt(relative, trackHeight, topLevelHeights);

        if (visual < 0)
        {
            visual = 0;
        }
        else if (visual >= this.totalSize)
        {
            visual = this.totalSize - 1;
        }

        this.toVisual = visual;
    }

    public boolean commit(ModifierTrackListModel model)
    {
        if (!this.isDragging() || model == null)
        {
            this.clear();

            return false;
        }

        int from = this.fromVisual;
        int to = this.toVisual;

        String prefix = this.regionPrefix;

        this.clear();

        return prefix.isEmpty() ? model.moveVisual(from, to) : model.moveInRegion(prefix, from, to);
    }

    public void clear()
    {
        this.draggingId = "";
        this.regionPrefix = "";
        this.fromVisual = -1;
        this.toVisual = -1;
        this.totalSize = 0;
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
     * Highlight index (concat index, or index inside the region), or -1.
     */
    public int getHighlightIndex()
    {
        return this.isDragging() ? this.toVisual : -1;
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
}
