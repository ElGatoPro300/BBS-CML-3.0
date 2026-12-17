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

    private final StructurePickerHistory history;

    private Tool tool = Tool.BOX;
    private State editBefore;
    private boolean recording = true;
    private BlockPos firstCorner;
    private int hovered = -1;
    private boolean subtract;
    private boolean applyToSelectedOnly = true;

    public StructurePickerSession(StructurePickerHistory history)
    {
        this.history = history;
    }

    /** The regions and which of them are marked, to go back to them. */
    public record State(List<StructurePickerRegion> regions, Set<Integer> selected)
    {}

    private static final class RegionsEntry implements StructurePickerHistory.Entry
    {
        private final StructurePickerSession session;
        private final State before;
        private final State after;

        private RegionsEntry(StructurePickerSession session, State before, State after)
        {
            this.session = session;
            this.before = before;
            this.after = after;
        }

        @Override
        public void undo()
        {
            this.session.restore(this.before);
        }

        @Override
        public void redo()
        {
            this.session.restore(this.after);
        }
    }

    public State capture()
    {
        return new State(new ArrayList<>(this.regions), new HashSet<>(this.selected));
    }

    public void restore(State state)
    {
        this.cancelInProgress();
        this.regions.clear();
        this.regions.addAll(state.regions());
        this.selected.clear();
        this.selected.addAll(state.selected());
        this.hovered = -1;
    }

    /** Runs a change of the regions and keeps it in the history, as one step, when it changed anything. */
    private void record(Runnable change)
    {
        if (!this.recording)
        {
            change.run();

            return;
        }

        State before = this.capture();

        change.run();

        State after = this.capture();

        if (!before.regions().equals(after.regions()))
        {
            this.history.push(new RegionsEntry(this, before, after));
        }
    }

    /** Starts a change that takes many ticks, a drag of the gizmo, to be kept as one step. */
    public void beginEdit()
    {
        this.editBefore = this.capture();
    }

    public void endEdit()
    {
        if (this.editBefore != null && !this.editBefore.regions().equals(this.regions))
        {
            this.history.push(new RegionsEntry(this, this.editBefore, this.capture()));
        }

        this.editBefore = null;
    }

    /** Runs a change of the regions that the caller keeps in the history by itself, together with a change of the world. */
    public void unrecorded(Runnable change)
    {
        this.recording = false;
        change.run();
        this.recording = true;
    }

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

    /** The index of the only region that is selected, or -1 if none or several are selected. */
    public int getSingleSelectedIndex()
    {
        if (this.selected.size() != 1)
        {
            return -1;
        }

        int index = this.selected.iterator().next();

        return index >= 0 && index < this.regions.size() ? index : -1;
    }

    /** The index of the only region that is selected when it is a box, which has editable corners; -1 otherwise. */
    public int getScalableIndex()
    {
        int index = this.getSingleSelectedIndex();

        return index >= 0 && this.regions.get(index).isBox() ? index : -1;
    }

    public void setPos1(BlockPos pos)
    {
        if (pos == null)
        {
            return;
        }

        if (this.subtract)
        {
            this.firstCorner = pos.toImmutable();

            return;
        }

        int index = this.getScalableIndex();

        if (index >= 0)
        {
            StructurePickerRegion current = this.regions.get(index);

            this.record(() -> this.regions.set(index, current.withPos1(pos)));
        }
        else
        {
            this.commit(StructurePickerRegion.box(pos, pos));
        }
    }

    public void setPos2(BlockPos pos)
    {
        if (pos == null)
        {
            return;
        }

        if (this.subtract)
        {
            BlockPos start = this.firstCorner != null ? this.firstCorner : pos;

            this.firstCorner = null;
            this.commit(StructurePickerRegion.box(start, pos));

            return;
        }

        int index = this.getScalableIndex();

        if (index >= 0)
        {
            StructurePickerRegion current = this.regions.get(index);

            this.record(() -> this.regions.set(index, current.withPos2(pos)));
        }
        else
        {
            this.commit(StructurePickerRegion.box(pos, pos));
        }
    }

    public void addNewBox(BlockPos pos)
    {
        if (pos == null)
        {
            return;
        }

        this.record(() ->
        {
            this.regions.add(StructurePickerRegion.box(pos, pos));
            this.selected.clear();
            this.selected.add(this.regions.size() - 1);
        });
    }

    public void selectOnly(int index)
    {
        this.selected.clear();

        if (index >= 0 && index < this.regions.size())
        {
            this.selected.add(index);
        }
    }

    public void setRegionPos1(int index, BlockPos pos1)
    {
        if (index < 0 || index >= this.regions.size() || !this.regions.get(index).isBox())
        {
            return;
        }

        StructurePickerRegion updated = this.regions.get(index).withPos1(pos1);

        if (this.editBefore != null)
        {
            this.regions.set(index, updated);
        }
        else
        {
            this.record(() -> this.regions.set(index, updated));
        }
    }

    public void setRegionPos2(int index, BlockPos pos2)
    {
        if (index < 0 || index >= this.regions.size() || !this.regions.get(index).isBox())
        {
            return;
        }

        StructurePickerRegion updated = this.regions.get(index).withPos2(pos2);

        if (this.editBefore != null)
        {
            this.regions.set(index, updated);
        }
        else
        {
            this.record(() -> this.regions.set(index, updated));
        }
    }

    public void replaceRecorded(int index, StructurePickerRegion region)
    {
        if (index < 0 || index >= this.regions.size() || region == null)
        {
            return;
        }

        if (this.editBefore != null)
        {
            this.regions.set(index, region);
        }
        else
        {
            this.record(() -> this.regions.set(index, region));
        }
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
        this.record(() -> this.doCommit(region));
    }

    private void doCommit(StructurePickerRegion region)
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
        this.record(this::doDeleteSelected);
    }

    private void doDeleteSelected()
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
        this.record(this::doClearAll);
    }

    private void doClearAll()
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
