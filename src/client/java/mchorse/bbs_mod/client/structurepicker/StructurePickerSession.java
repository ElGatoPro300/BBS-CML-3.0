package mchorse.bbs_mod.client.structurepicker;

import mchorse.bbs_mod.items.StructurePickerRegion;

import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What the player has selected with the structure picker: the regions, which of them are marked, and the one being drawn now. */
public class StructurePickerSession
{
    public enum Tool
    {
        BOX,
        BLOCK
    }

    private final List<StructurePickerRegion> regions = new ArrayList<>();
    private final Set<Integer> selected = new HashSet<>();
    private final Set<BlockPos> stroke = new HashSet<>();

    private Tool tool = Tool.BOX;
    private BlockPos firstCorner;
    private int hovered = -1;
    private boolean subtract;
    private boolean applyToSelectedOnly = true;

    public Tool getTool()
    {
        return this.tool;
    }

    public void setTool(Tool tool)
    {
        this.cancelInProgress();
        this.tool = tool;
    }

    public boolean isSubtract()
    {
        return this.subtract;
    }

    public void setSubtract(boolean subtract)
    {
        this.subtract = subtract;
    }

    public boolean isApplyToSelectedOnly()
    {
        return this.applyToSelectedOnly;
    }

    public void setApplyToSelectedOnly(boolean applyToSelectedOnly)
    {
        this.applyToSelectedOnly = applyToSelectedOnly;
    }

    public List<StructurePickerRegion> getRegions()
    {
        return this.regions;
    }

    public boolean isSelected(int index)
    {
        return this.selected.contains(index);
    }

    public boolean hasSelection()
    {
        return !this.selected.isEmpty();
    }

    public int getHovered()
    {
        return this.hovered;
    }

    public void setHovered(int hovered)
    {
        this.hovered = hovered;
    }

    public BlockPos getFirstCorner()
    {
        return this.firstCorner;
    }

    public Set<BlockPos> getStroke()
    {
        return this.stroke;
    }

    public boolean hasInProgress()
    {
        return this.firstCorner != null || !this.stroke.isEmpty();
    }

    /** The index of the only region that is selected when it is a box, which the gizmo can resize; -1 otherwise. */
    public int getScalableIndex()
    {
        if (this.selected.size() != 1)
        {
            return -1;
        }

        int index = this.selected.iterator().next();

        return index < this.regions.size() && this.regions.get(index).isBox() ? index : -1;
    }

    public void beginBox(BlockPos corner)
    {
        this.firstCorner = corner.toImmutable();
    }

    public void finishBox(BlockPos second)
    {
        if (this.firstCorner != null)
        {
            this.commit(StructurePickerRegion.box(this.firstCorner, second));
        }

        this.firstCorner = null;
    }

    public void paint(BlockPos pos)
    {
        this.stroke.add(pos.toImmutable());
    }

    public void finishStroke()
    {
        StructurePickerRegion region = StructurePickerRegion.blocks(this.stroke);

        this.stroke.clear();

        if (region != null)
        {
            this.commit(region);
        }
    }

    public void cancelInProgress()
    {
        this.firstCorner = null;
        this.stroke.clear();
    }

    /** Adds the region as a new one and marks it, or, with subtract on, takes its blocks out of the regions it touches. */
    private void commit(StructurePickerRegion region)
    {
        if (!this.subtract)
        {
            this.regions.add(region);
            this.selected.clear();
            this.selected.add(this.regions.size() - 1);

            return;
        }

        boolean scoped = this.applyToSelectedOnly && !this.selected.isEmpty();
        List<StructurePickerRegion> next = new ArrayList<>();
        Set<Integer> nextSelected = new HashSet<>();

        for (int i = 0; i < this.regions.size(); i++)
        {
            StructurePickerRegion current = this.regions.get(i);
            StructurePickerRegion left = scoped && !this.selected.contains(i) ? current : current.subtract(region);

            if (left != null)
            {
                if (this.selected.contains(i))
                {
                    nextSelected.add(next.size());
                }

                next.add(left);
            }
        }

        this.regions.clear();
        this.regions.addAll(next);
        this.selected.clear();
        this.selected.addAll(nextSelected);
    }

    /** Marks the region; without additive it is the only one marked, and with it the mark of the region is toggled. */
    public void select(int index, boolean additive)
    {
        if (!additive)
        {
            boolean only = this.selected.size() == 1 && this.selected.contains(index);

            this.selected.clear();

            if (!only)
            {
                this.selected.add(index);
            }

            return;
        }

        if (!this.selected.remove(index))
        {
            this.selected.add(index);
        }
    }

    public void clearSelection()
    {
        this.selected.clear();
    }

    public void replace(int index, StructurePickerRegion region)
    {
        this.regions.set(index, region);
    }

    public void deleteSelected()
    {
        List<StructurePickerRegion> next = new ArrayList<>();

        for (int i = 0; i < this.regions.size(); i++)
        {
            if (!this.selected.contains(i))
            {
                next.add(this.regions.get(i));
            }
        }

        this.regions.clear();
        this.regions.addAll(next);
        this.selected.clear();
        this.hovered = -1;
    }

    public void clearAll()
    {
        this.cancelInProgress();
        this.regions.clear();
        this.selected.clear();
        this.hovered = -1;
    }

    /** Whether there is something an action of the panel can be applied to. */
    public boolean canApply()
    {
        return this.applyToSelectedOnly ? !this.selected.isEmpty() : !this.regions.isEmpty();
    }

    /** The blocks the actions of the panel work on: the regions marked, or all of them. */
    public Set<BlockPos> getTargetBlocks()
    {
        Set<BlockPos> blocks = new HashSet<>();

        for (int i = 0; i < this.regions.size(); i++)
        {
            if (!this.applyToSelectedOnly || this.selected.contains(i))
            {
                blocks.addAll(this.regions.get(i).getBlocks());
            }
        }

        return blocks;
    }

    /** Removes the regions the actions of the panel worked on. */
    public void removeTargets()
    {
        if (this.applyToSelectedOnly)
        {
            this.deleteSelected();
        }
        else
        {
            this.clearAll();
        }
    }
}
