package mchorse.bbs_mod.models.editor;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.undo.IUndo;
import mchorse.bbs_mod.utils.undo.UndoManager;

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
        private final MapType before;
        private final MapType after;

        private Snapshot(MapType before, MapType after)
        {
            this.before = before;
            this.after = after;
        }

        @Override
        public IUndo<ModelSettings> noMerging()
        {
            return this;
        }

        @Override
        public boolean isMergeable(IUndo<ModelSettings> undo)
        {
            return false;
        }

        @Override
        public void merge(IUndo<ModelSettings> undo)
        {}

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
