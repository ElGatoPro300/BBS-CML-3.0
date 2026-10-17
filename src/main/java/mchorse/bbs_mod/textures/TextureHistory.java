package mchorse.bbs_mod.textures;

import mchorse.bbs_mod.data.storage.DataBytesStorage;
import mchorse.bbs_mod.data.storage.DataGzipStorage;
import mchorse.bbs_mod.utils.undo.IUndo;
import mchorse.bbs_mod.utils.undo.UndoManager;

import java.io.IOException;
import java.util.Arrays;

/** One transaction per gesture, compressed snapshots, bounded history and explicit save point. */
public final class TextureHistory
{
    private static final long BYTE_BUDGET = 128L * 1024L * 1024L;
    private final TextureProject project;
    private final UndoManager<TextureProject> manager = new UndoManager<>(200);
    private byte[] before;
    private long revision;
    private long nextRevision;
    private long savedRevision;

    public TextureHistory(TextureProject project)
    {
        this.project = project;
    }

    public void begin()
    {
        if (this.before == null)
        {
            this.before = snapshot(this.project);
        }
    }

    public boolean commit()
    {
        if (this.before == null)
        {
            return false;
        }

        byte[] after = snapshot(this.project);
        byte[] previous = this.before;
        this.before = null;

        if (Arrays.equals(previous, after))
        {
            return false;
        }

        this.manager.pushUndo(new SnapshotUndo(previous, after, this.revision, ++this.nextRevision));
        this.revision = this.nextRevision;

        while (this.manager.getTotalUndos() > 1 && this.bytes() > BYTE_BUDGET)
        {
            this.manager.discardOldestUndo();
        }

        return true;
    }

    public void cancel()
    {
        if (this.before != null)
        {
            restore(this.project, this.before);
            this.before = null;
        }
    }

    public boolean undo()
    {
        this.commit();
        return this.manager.undo(this.project);
    }

    public boolean redo()
    {
        this.commit();
        return this.manager.redo(this.project);
    }

    public boolean canUndo()
    {
        return this.manager.getCurrentUndoIndex() >= 0;
    }

    public boolean canRedo()
    {
        return this.manager.getCurrentUndoIndex() + 1 < this.manager.getTotalUndos();
    }

    public void markSaved()
    {
        this.commit();
        this.savedRevision = this.revision;
    }

    public boolean isDirty()
    {
        return this.before != null || this.revision != this.savedRevision;
    }

    public long revision()
    {
        return this.revision;
    }

    private long bytes()
    {
        long bytes = 0L;

        for (IUndo<TextureProject> undo : this.manager.getUndos())
        {
            SnapshotUndo snapshot = (SnapshotUndo) undo;
            bytes += snapshot.before.length + snapshot.after.length;
        }

        return bytes;
    }

    public static byte[] snapshot(TextureProject project)
    {
        try
        {
            DataBytesStorage storage = new DataBytesStorage();
            new DataGzipStorage(storage).write(project.toData());
            return storage.getBytes();
        }
        catch (IOException e)
        {
            throw new IllegalStateException("Unable to snapshot the texture document", e);
        }
    }

    public static void restore(TextureProject project, byte[] bytes)
    {
        try
        {
            DataBytesStorage storage = new DataBytesStorage();
            storage.setBytes(bytes);
            project.fromData(new DataGzipStorage(storage).read());

            if (!project.valid())
            {
                throw new IllegalArgumentException("Invalid texture project");
            }
        }
        catch (IOException e)
        {
            throw new IllegalArgumentException("Unable to restore the texture document", e);
        }
    }

    private final class SnapshotUndo implements IUndo<TextureProject>
    {
        private final byte[] before;
        private final byte[] after;
        private final long previousRevision;
        private final long followingRevision;

        private SnapshotUndo(byte[] before, byte[] after, long previousRevision, long followingRevision)
        {
            this.before = before;
            this.after = after;
            this.previousRevision = previousRevision;
            this.followingRevision = followingRevision;
        }

        @Override
        public IUndo<TextureProject> noMerging()
        {
            return this;
        }

        @Override
        public boolean isMergeable(IUndo<TextureProject> undo)
        {
            return false;
        }

        @Override
        public void merge(IUndo<TextureProject> undo)
        {}

        @Override
        public void undo(TextureProject project)
        {
            restore(project, this.before);
            TextureHistory.this.revision = this.previousRevision;
        }

        @Override
        public void redo(TextureProject project)
        {
            restore(project, this.after);
            TextureHistory.this.revision = this.followingRevision;
        }
    }
}
