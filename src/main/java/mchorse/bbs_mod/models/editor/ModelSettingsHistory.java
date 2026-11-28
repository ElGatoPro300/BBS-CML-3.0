package mchorse.bbs_mod.models.editor;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.undo.IUndo;
import mchorse.bbs_mod.utils.undo.UndoManager;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/** Document-owned history, retained while another document tab is active. */
public final class ModelSettingsHistory
{
    private final UndoManager<ModelSettings> history = new UndoManager<>(100);
    private MapType before;

    public void begin(ModelSettings settings)
    {
        this.before = settings.toData().asMap();
    }

    public void end(ModelSettings settings)
    {
        MapType after = settings.toData().asMap();
        if (this.before != null && !this.before.equals(after))
        {
            this.history.pushUndo(new Snapshot(this.before, after));
        }
        this.before = null;
    }

    public boolean undo(ModelSettings settings)
    {
        return this.history.undo(settings);
    }

    public boolean redo(ModelSettings settings)
    {
        return this.history.redo(settings);
    }

    private static final class Snapshot implements IUndo<ModelSettings>
    {
        /** Changes of the same values that come closer than this (the ticks of the wheel over a field, the keys of a text) are one step of the history. */
        private static final long MERGE_WINDOW_NANOS = 600_000_000L;

        private final MapType before;
        private MapType after;
        private final Set<String> keys;
        private long time;
        private boolean locked;

        private Snapshot(MapType before, MapType after)
        {
            this.before = before;
            this.after = after;
            this.keys = changedKeys(before, after);
            this.time = System.nanoTime();
        }

        private static Set<String> changedKeys(MapType before, MapType after)
        {
            Set<String> keys = new HashSet<>(before.keys());

            keys.addAll(after.keys());
            keys.removeIf((key) -> Objects.equals(before.get(key), after.get(key)));

            return keys;
        }

        @Override
        public IUndo<ModelSettings> noMerging()
        {
            this.locked = true;

            return this;
        }

        @Override
        public boolean isMergeable(IUndo<ModelSettings> undo)
        {
            return undo instanceof Snapshot other && !this.locked && !other.locked && this.keys.equals(other.keys)
                && Math.abs(other.time - this.time) <= MERGE_WINDOW_NANOS;
        }

        @Override
        public void merge(IUndo<ModelSettings> undo)
        {
            if (undo instanceof Snapshot other)
            {
                this.after = other.after;
                this.time = other.time;
            }
        }

        @Override
        public void undo(ModelSettings settings)
        {
            settings.fromData(this.before);
        }

        @Override
        public void redo(ModelSettings settings)
        {
            settings.fromData(this.after);
        }
    }
}
