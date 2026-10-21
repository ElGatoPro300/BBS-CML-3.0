package mchorse.bbs_mod.api.values;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import java.util.Objects;

/** Immutable data copies describing a proposed change, before any local mutation. */
public final class ValueEditRequest
{
    private final BaseValue target;
    private final BaseType before;
    private final BaseType after;
    private final int flag;
    private final Origin origin;

    public ValueEditRequest(BaseValue target, BaseType after, int flag, Origin origin)
    {
        this.target = Objects.requireNonNull(target);
        this.before = target.toData().copy();
        this.after = Objects.requireNonNull(after).copy();
        this.flag = flag;
        this.origin = Objects.requireNonNull(origin);
    }

    public BaseValue target() { return this.target; }
    public BaseType before() { return this.before.copy(); }
    public BaseType after() { return this.after.copy(); }
    public int flag() { return this.flag; }
    public Origin origin() { return this.origin; }

    public enum Origin
    {
        LOCAL,
        UNDO,
        REDO
    }
}
