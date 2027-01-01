package mchorse.bbs_mod.ui.model_blocks;

import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.undo.IUndo;
import mchorse.bbs_mod.utils.undo.UndoManager;

import net.minecraft.core.BlockPos;

import java.util.HashSet;
import java.util.Set;

/**
 * Snapshot undo for model-block properties (2.2 behaviour, extracted collaborator).
 *
 * <p>Discrete edits wrap {@link #beginCapture}/{@link #endCapture}. Consecutive
 * transform-only steps merge so a gizmo drag stays one Ctrl+Z; form picks never merge
 * with later transforms.</p>
 */
public class ModelBlockUndoHandler
{
    public interface Host
    {
        ModelBlockEntity getModelBlock();

        Iterable<ModelBlockEntity> listModelBlocks();

        void selectModelBlock(ModelBlockEntity entity);

        void refillInspector();

        void markDirty(ModelBlockEntity entity);

        void saveIfNotEditing(ModelBlockEntity entity);
    }

    private static final Set<String> TRANSFORM_KEYS = Set.of(
        "transform",
        "transformThirdPerson",
        "transformInventory",
        "transformFirstPerson"
    );

    private final Host host;
    private UndoManager<Host> undoManager = new UndoManager<>(100);
    private MapType pendingBefore;

    public ModelBlockUndoHandler(Host host)
    {
        this.host = host;
    }

    /** Clear history when the selected block changes (or selection is cleared). */
    public void reset()
    {
        this.undoManager = new UndoManager<>(100);
        this.pendingBefore = null;
    }

    public void beginCapture()
    {
        ModelBlockEntity block = this.host.getModelBlock();

        if (block == null)
        {
            return;
        }

        if (this.pendingBefore == null)
        {
            this.pendingBefore = block.getProperties().toData();
        }
    }

    public void endCapture()
    {
        ModelBlockEntity block = this.host.getModelBlock();

        if (block == null || this.pendingBefore == null)
        {
            return;
        }

        MapType before = this.pendingBefore;

        this.pendingBefore = null;

        MapType after = block.getProperties().toData();

        if (before.equals(after))
        {
            return;
        }

        this.undoManager.pushUndo(new PropertiesUndo(block.getBlockPos(), before, after));
        this.host.markDirty(block);
        this.host.saveIfNotEditing(block);
    }

    public boolean undo()
    {
        return this.undoManager.undo(this.host);
    }

    public boolean redo()
    {
        return this.undoManager.redo(this.host);
    }

    /** Capture around a mutation that may change properties. */
    public void capture(Runnable mutation)
    {
        this.beginCapture();
        mutation.run();
        this.endCapture();
    }

    void applySnapshot(BlockPos pos, MapType data)
    {
        ModelBlockEntity block = this.host.getModelBlock();

        if (block == null || !block.getBlockPos().equals(pos))
        {
            for (ModelBlockEntity candidate : this.host.listModelBlocks())
            {
                if (candidate != null && candidate.getBlockPos().equals(pos))
                {
                    block = candidate;
                    this.host.selectModelBlock(candidate);

                    break;
                }
            }
        }

        if (block == null || !block.getBlockPos().equals(pos))
        {
            return;
        }

        block.getProperties().fromData(data);
        this.host.markDirty(block);
        this.host.refillInspector();
        this.host.saveIfNotEditing(block);
    }

    private class PropertiesUndo implements IUndo<Host>
    {
        private final BlockPos pos;
        private final MapType before;
        private MapType after;
        private boolean mergable = true;

        private PropertiesUndo(BlockPos pos, MapType before, MapType after)
        {
            this.pos = pos;
            this.before = before;
            this.after = after;
        }

        @Override
        public IUndo<Host> noMerging()
        {
            this.mergable = false;

            return this;
        }

        @Override
        public boolean isMergeable(IUndo<Host> undo)
        {
            if (!this.mergable || !(undo instanceof PropertiesUndo other) || !this.pos.equals(other.pos))
            {
                return false;
            }

            /* Only coalesce consecutive transform/gizmo edits — merging a form pick with a
             * later gizmo move made Ctrl+Z restore the previous form as well (2.2). */
            return isTransformOnlyChange(this.before, this.after)
                && isTransformOnlyChange(other.before, other.after);
        }

        @Override
        public void merge(IUndo<Host> undo)
        {
            PropertiesUndo other = (PropertiesUndo) undo;

            this.after = other.after;
        }

        @Override
        public void undo(Host context)
        {
            ModelBlockUndoHandler.this.applySnapshot(this.pos, this.before);
        }

        @Override
        public void redo(Host context)
        {
            ModelBlockUndoHandler.this.applySnapshot(this.pos, this.after);
        }

        private static boolean isTransformOnlyChange(MapType before, MapType after)
        {
            if (before == null || after == null)
            {
                return false;
            }

            Set<String> keys = new HashSet<>();

            keys.addAll(before.keys());
            keys.addAll(after.keys());

            boolean anyChange = false;

            for (String key : keys)
            {
                String a = before.has(key) ? String.valueOf(before.get(key)) : "";
                String b = after.has(key) ? String.valueOf(after.get(key)) : "";

                if (a.equals(b))
                {
                    continue;
                }

                anyChange = true;

                if (!TRANSFORM_KEYS.contains(key))
                {
                    return false;
                }
            }

            return anyChange;
        }
    }
}
