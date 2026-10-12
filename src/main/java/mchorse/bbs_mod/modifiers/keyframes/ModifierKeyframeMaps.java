package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Stores per-modifier-instance keyframe channels keyed by canonical path strings
 * (see {@link ModifierKeyframePaths}).
 *
 * <p>Extends {@link ValueGroup} so that the standard {@code toData} / {@code fromData}
 * round-trip delegates to each registered {@link KeyframeChannel}.
 *
 * <p>Empty channels are skipped during serialization ({@link #canPersist}) so the
 * persisted data stays compact when the user has not yet keyed a parameter.
 */
public class ModifierKeyframeMaps extends ValueGroup
{
    /* Raw channel map for O(1) lookup; mirrors ValueGroup children for I/O */
    private final Map<String, KeyframeChannel<?>> channels = new HashMap<>();

    public ModifierKeyframeMaps(String id)
    {
        super(id);
    }

    /* -------------------------------------------------------------------
     * Channel access
     * ------------------------------------------------------------------- */

    /**
     * Returns the channel at {@code path}, creating it with the supplied
     * {@code factory} if it does not yet exist.
     *
     * @param path    canonical path built by {@link ModifierKeyframePaths#path}
     * @param factory factory used to create the channel when missing
     * @return existing or newly created channel; {@code null} if {@code path} is
     *         blank
     */
    public KeyframeChannel<?> getOrCreate(String path, IKeyframeFactory<?> factory)
    {
        if (path == null || path.isEmpty())
        {
            return null;
        }

        KeyframeChannel<?> existing = this.channels.get(path);

        if (existing != null)
        {
            return existing;
        }

        KeyframeChannel<?> channel = new KeyframeChannel<>(path, factory);

        this.channels.put(path, channel);
        this.add(channel);

        return channel;
    }

    /**
     * Returns the channel at {@code path}, or {@code null} if it has not been
     * created yet.
     *
     * @param path canonical path
     * @return channel or {@code null}
     */
    public KeyframeChannel<?> get(String path)
    {
        if (path == null || path.isEmpty())
        {
            return null;
        }

        return this.channels.get(path);
    }

    /**
     * Invokes {@code consumer} for every registered channel path (including empty).
     */
    public void forEachPath(Consumer<String> consumer)
    {
        if (consumer == null)
        {
            return;
        }

        for (String path : this.channels.keySet())
        {
            consumer.accept(path);
        }
    }

    /**
     * {@code true} if any non-empty channel exists for {@code instanceId}.
     */
    public boolean hasNonEmptyChannelsForInstance(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return false;
        }

        String prefix = ModifierKeyframePaths.instancePrefix(instanceId);

        if (prefix.isEmpty())
        {
            return false;
        }

        for (Map.Entry<String, KeyframeChannel<?>> entry : this.channels.entrySet())
        {
            if (entry.getKey().startsWith(prefix) && entry.getValue() != null && !entry.getValue().isEmpty())
            {
                return true;
            }
        }

        return false;
    }

    /**
     * Removes all keyframe channels associated with {@code instanceId}.
     *
     * @param instanceId canonical modifier instance id
     */
    public void removeChannelsForInstance(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        String prefix = ModifierKeyframePaths.instancePrefix(instanceId);

        if (prefix.isEmpty())
        {
            return;
        }

        Iterator<Map.Entry<String, KeyframeChannel<?>>> iterator = this.channels.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<String, KeyframeChannel<?>> entry = iterator.next();

            if (entry.getKey().startsWith(prefix))
            {
                this.remove(entry.getValue());
                iterator.remove();
            }
        }
    }

    /* -------------------------------------------------------------------
     * Timeline support
     * ------------------------------------------------------------------- */

    /**
     * Shifts every keyframe in every channel by {@code tick} ticks.
     * Used when a clip is offset on the timeline.
     *
     * @param tick offset in ticks (may be negative)
     */
    public void shift(float tick)
    {
        for (KeyframeChannel<?> channel : this.channels.values())
        {
            channel.moveX(tick);
        }
    }

    /* -------------------------------------------------------------------
     * Serialization
     * ------------------------------------------------------------------- */

    /**
     * Rebuilds the channel map from persisted data.
     *
     * <p>Reads a flat {@link MapType} where each key is a channel path and each
     * value is a channel map produced by {@link KeyframeChannel#toData()}.
     * Only entries whose factory type is registered in
     * {@link KeyframeFactories#FACTORIES} are accepted; unknown entries are
     * silently dropped to avoid breaking the domain layer with unknown types.
     */
    @Override
    public void fromData(BaseType data)
    {
        this.removeAll();
        this.channels.clear();

        if (!data.isMap())
        {
            return;
        }

        MapType map = data.asMap();

        for (Map.Entry<String, BaseType> entry : map)
        {
            String path = entry.getKey();
            BaseType value = entry.getValue();

            if (!value.isMap())
            {
                continue;
            }

            MapType channelMap = value.asMap();
            String typeKey = channelMap.getString("type");

            if (!KeyframeFactories.FACTORIES.containsKey(typeKey))
            {
                continue;
            }

            KeyframeChannel<?> channel = new KeyframeChannel<>(path, null);

            channel.fromData(channelMap);

            if (channel.getFactory() == null)
            {
                continue;
            }

            this.channels.put(path, channel);
            this.add(channel);
        }
    }

    /**
     * Skips empty channels during serialization so that the persisted map
     * contains only paths that actually carry keyframe data.
     */
    @Override
    protected boolean canPersist(BaseValue value)
    {
        if (value instanceof KeyframeChannel<?> channel)
        {
            return !channel.isEmpty();
        }

        return super.canPersist(value);
    }
}
