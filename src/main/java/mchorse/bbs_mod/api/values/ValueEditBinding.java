package mchorse.bbs_mod.api.values;

import mchorse.bbs_mod.api.values.ValueEditRequest.Origin;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import java.util.Objects;

/** Per-root capability; use BaseValue.bindEdits and keep all access on the owning thread. */
public final class ValueEditBinding implements AutoCloseable
{
    private final BaseValue root;
    private final Thread thread = Thread.currentThread();
    private ValueEditHandler handler;
    private boolean applying;
    private boolean handling;

    public ValueEditBinding(BaseValue root, ValueEditHandler handler)
    {
        this.root = Objects.requireNonNull(root);
        this.handler = Objects.requireNonNull(handler);
    }

    public boolean isApplying()
    {
        this.checkThread();

        return this.applying;
    }

    public void delegate(BaseValue target, BaseType data, int flag, Origin origin)
    {
        this.checkTarget(target);

        ValueEditRequest request = new ValueEditRequest(target, data, flag, origin);

        this.invoke(() -> this.handler.edit(request));
    }

    /** Applies validated canonical data without local callbacks or a second request. */
    public void applyConfirmed(BaseValue target, BaseType data)
    {
        this.checkTarget(target);

        if (this.applying)
        {
            throw new IllegalStateException("Reentrant confirmed edit");
        }

        BaseType copy = data == null ? null : data.copy();
        BaseType previous = target.toData();
        BaseType before = previous == null ? null : previous.copy();

        this.applying = true;

        try
        {
            target.fromData(copy);
        }
        catch (RuntimeException failure)
        {
            try
            {
                target.fromData(before);
            }
            catch (RuntimeException rollback)
            {
                failure.addSuppressed(rollback);
            }

            throw failure;
        }
        finally
        {
            this.applying = false;
        }
    }

    public void requestUndo()
    {
        this.checkTarget(this.root);
        this.invoke(() -> this.handler.undo());
    }

    public void requestRedo()
    {
        this.checkTarget(this.root);
        this.invoke(() -> this.handler.redo());
    }

    public void requestSave()
    {
        this.checkTarget(this.root);
        this.invoke(() -> this.handler.save());
    }

    @Override
    public void close()
    {
        this.checkThread();

        if (this.applying || this.handling)
        {
            throw new IllegalStateException("Cannot close an active edit callback");
        }

        this.root.releaseEdits(this);
        this.handler = null;
    }

    private void checkTarget(BaseValue target)
    {
        this.checkThread();

        if (this.handler == null || this.root.getEditBinding() != this || target.getRoot() != this.root)
        {
            throw new IllegalStateException("Inactive binding or foreign edit target");
        }
    }

    private void invoke(Runnable action)
    {
        if (this.handling || this.applying)
        {
            throw new IllegalStateException("Reentrant edit request");
        }

        this.handling = true;

        try
        {
            action.run();
        }
        finally
        {
            this.handling = false;
        }
    }

    private void checkThread()
    {
        if (Thread.currentThread() != this.thread)
        {
            throw new IllegalStateException("Edit binding accessed outside its owner thread");
        }
    }
}
