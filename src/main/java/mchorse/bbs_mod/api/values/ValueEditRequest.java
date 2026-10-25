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
        BaseType previous = target.toData();
        this.before = previous == null ? null : previous.copy();
        this.after = after == null ? null : after.copy();
        this.flag = flag;
        this.origin = Objects.requireNonNull(origin);
    }

    public BaseValue target() { return this.target; }
    public BaseType before() { return this.before == null ? null : this.before.copy(); }
    public BaseType after() { return this.after == null ? null : this.after.copy(); }
    public int flag() { return this.flag; }
    public Origin origin() { return this.origin; }

    public enum Origin
    {
        LOCAL,
        UNDO,
        REDO
    }
}
