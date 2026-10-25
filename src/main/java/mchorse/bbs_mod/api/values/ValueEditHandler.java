package mchorse.bbs_mod.api.values;

/** A delegated request is not an acknowledgement. Unsupported actions remain unchanged. */
@FunctionalInterface
public interface ValueEditHandler
{
    void edit(ValueEditRequest request);

    default void undo()
    {}

    default void redo()
    {}

    default void save()
    {}
}
