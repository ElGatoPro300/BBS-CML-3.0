package mchorse.bbs_mod.utils.manager;

import mchorse.bbs_mod.data.IDataSerializable;
import mchorse.bbs_mod.data.types.MapType;

import java.util.Collection;
import java.util.function.Consumer;

public interface IManager <T extends IDataSerializable>
{
    boolean exists(String name);

    public default T create(String id)
    {
        return this.create(id, null);
    }

    public T create(String id, MapType data);

    public T load(String id);

    public boolean save(String name, MapType mapType);

    /**
     * Saves without making the caller wait for the write. {@code mapType} must not be touched
     * afterwards. Returns whether the save was accepted; a failed write is reported by the writer.
     * Managers without a deferred path just save right away.
     */
    public default boolean saveDeferred(String name, MapType mapType)
    {
        return this.save(name, mapType);
    }

    /** The same, telling {@code callback} whether the document was written. It can be called on another thread. */
    public default void saveDeferred(String name, MapType mapType, Consumer<Boolean> callback)
    {
        callback.accept(this.save(name, mapType));
    }

    public boolean rename(String from, String to);

    public boolean delete(String name);

    public Collection<String> getKeys();
}
