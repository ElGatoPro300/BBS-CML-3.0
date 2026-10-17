package mchorse.bbs_mod.ui.dashboard.textures.undo;

import mchorse.bbs_mod.utils.resources.Pixels;
import mchorse.bbs_mod.utils.undo.IUndo;

import java.util.function.Consumer;

public final class ImageSnapshotUndo implements IUndo<Pixels>
{
    private final ImageSnapshot before;
    private final ImageSnapshot after;
    private final Consumer<Pixels> replace;

    public ImageSnapshotUndo(ImageSnapshot before, ImageSnapshot after, Consumer<Pixels> replace)
    {
        this.before = before;
        this.after = after;
        this.replace = replace;
    }

    @Override
    public IUndo<Pixels> noMerging()
    {
        return this;
    }

    @Override
    public boolean isMergeable(IUndo<Pixels> undo)
    {
        return false;
    }

    @Override
    public void merge(IUndo<Pixels> undo)
    {}

    @Override
    public void undo(Pixels context)
    {
        this.replace.accept(this.before.restore());
    }

    @Override
    public void redo(Pixels context)
    {
        this.replace.accept(this.after.restore());
    }
}
