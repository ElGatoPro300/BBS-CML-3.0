package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Stores per-modifier-instance keyframe channels keyed by canonical path strings
 * (see {@link ModifierKeyframePaths}), plus the active compact/expanded bank
 * flag per instance (approach B / P1).
 *
 * <p>Extends {@link ValueGroup} so that the standard {@code toData} / {@code fromData}
 * round-trip delegates to each registered {@link KeyframeChannel}.
 *
 * <p>Empty channels are skipped during serialization ({@link #canPersist}) so the
 * persisted data stays compact when the user has not yet keyed a parameter.
 */
public class ModifierKeyframeMaps extends ValueGroup
{
    private static final String ACTIVE_BANKS_KEY = "__active_banks";

    /* Raw channel map for O(1) lookup; mirrors ValueGroup children for I/O */
    private final Map<String, KeyframeChannel<?>> channels = new HashMap<>();
    private ModifierOverrides evaluationOverrides;
    /**
     * Per-instance active bank; missing = {@link ModifierKeyframeBank#EXPANDED}
     * (fold UI replaces compact bank; compact paths stay dormant).
     */
    private final Map<String, ModifierKeyframeBank> activeBanks = new HashMap<>();

    public ModifierKeyframeMaps(String id)
    {
        super(id);
    }

    public ModifierKeyframeBank getActiveBank(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return ModifierKeyframeBank.EXPANDED;
        }

        ModifierKeyframeBank bank = this.activeBanks.get(instanceId);

        return bank == null ? ModifierKeyframeBank.EXPANDED : bank;
    }

    public void setActiveBank(String instanceId, ModifierKeyframeBank bank)
    {
        if (instanceId == null || instanceId.isEmpty() || bank == null)
        {
            return;
        }

        this.activeBanks.put(instanceId, bank);
        this.preNotify(0);
        this.postNotify(0);
    }

    /** Ensures playback/UI use the expanded bank (compact bank is unused). */
    public void ensureExpandedBank(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        if (this.getActiveBank(instanceId) != ModifierKeyframeBank.EXPANDED)
        {
            this.setActiveBank(instanceId, ModifierKeyframeBank.EXPANDED);
        }
        else if (!this.activeBanks.containsKey(instanceId))
        {
            this.activeBanks.put(instanceId, ModifierKeyframeBank.EXPANDED);
        }
    }

    public boolean isExpandedBankActive(String instanceId)
    {
        return this.getActiveBank(instanceId) == ModifierKeyframeBank.EXPANDED;
    }

    /* -------------------------------------------------------------------
     * Channel access
     * ------------------------------------------------------------------- */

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

    public KeyframeChannel<?> get(String path)
    {
        if (path == null || path.isEmpty())
        {
            return null;
        }

        return this.channels.get(path);
    }

    /**
     * Overrides of the evaluation in progress on this host (rules of the
     * Variables modifiers), or {@code null}. Per-host scratch set by the
     * evaluation entry points before the modifiers resolve their parameters
     * and never saved; replaced by explicit per-instance contexts when
     * generators arrive.
     */
    public ModifierOverrides getEvaluationOverrides()
    {
        return this.evaluationOverrides;
    }

    public void setEvaluationOverrides(ModifierOverrides overrides)
    {
        this.evaluationOverrides = overrides;
    }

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
     * Order-independent digest of the channel objects of an instance (count and identity): it changes when a channel is
     * removed, added or replaced, as an undo does, even if the paths stay the same.
     */
    public int channelIdentityDigest(String instanceId)
    {
        String prefix = ModifierKeyframePaths.instancePrefix(instanceId);
        int digest = 0;
        int count = 0;

        if (prefix.isEmpty())
        {
            return 0;
        }

        for (Map.Entry<String, KeyframeChannel<?>> entry : this.channels.entrySet())
        {
            if (entry.getKey().startsWith(prefix))
            {
                digest += System.identityHashCode(entry.getValue());
                count += 1;
            }
        }

        return digest * 31 + count;
    }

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

    public boolean hasNonEmptyChannelsForBank(String instanceId, ModifierKeyframeBank bank)
    {
        if (instanceId == null || instanceId.isEmpty() || bank == null)
        {
            return false;
        }

        String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);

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

        boolean hadBank = this.activeBanks.containsKey(instanceId);
        boolean hadChannel = false;

        for (String path : this.channels.keySet())
        {
            if (path != null && path.startsWith(prefix))
            {
                hadChannel = true;

                break;
            }
        }

        if (!hadChannel && !hadBank)
        {
            return;
        }

        /* Snapshot whole maps so Ctrl+Z after remove/clear restores keys
         * (compact + expanded banks share this prefix). */
        this.preNotify(IValueListener.FLAG_UNMERGEABLE);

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

        this.activeBanks.remove(instanceId);
        this.postNotify(IValueListener.FLAG_UNMERGEABLE);
    }

    /**
     * Renames channels in one undoable step. A source that is missing, or a
     * destination that already exists, is skipped.
     */
    public void renameChannels(Map<String, String> renames)
    {
        if (renames == null || renames.isEmpty())
        {
            return;
        }

        this.preNotify(IValueListener.FLAG_UNMERGEABLE);

        for (Map.Entry<String, String> entry : renames.entrySet())
        {
            KeyframeChannel<?> channel = this.channels.get(entry.getKey());

            if (channel == null || this.channels.containsKey(entry.getValue()))
            {
                continue;
            }

            this.channels.remove(entry.getKey());
            this.remove(channel);
            channel.setId(entry.getValue());
            this.channels.put(entry.getValue(), channel);
            this.add(channel);
        }

        this.postNotify(IValueListener.FLAG_UNMERGEABLE);
    }

    /**
     * Removes exactly these channels in one undoable step.
     */
    public void removeChannels(Collection<String> paths)
    {
        if (paths == null || paths.isEmpty())
        {
            return;
        }

        this.preNotify(IValueListener.FLAG_UNMERGEABLE);

        for (String path : paths)
        {
            KeyframeChannel<?> channel = this.channels.remove(path);

            if (channel != null)
            {
                this.remove(channel);
            }
        }

        this.postNotify(IValueListener.FLAG_UNMERGEABLE);
    }

    /**
     * Drops companion weight channels and Phase extras for one Replay binding
     * under both banks ({@code …/replay/&lt;bindingId&gt;/…} and
     * {@code …/phase/bindings/&lt;bindingId&gt;/…}). Used when bake demote strips
     * film-only bindings or the inspector removes a binding.
     */
    public void removeChannelsForReplayBinding(String instanceId, String bindingId)
    {
        if (instanceId == null || instanceId.isEmpty()
            || bindingId == null || bindingId.isEmpty())
        {
            return;
        }

        String instancePrefix = ModifierKeyframePaths.instancePrefix(instanceId);

        if (instancePrefix.isEmpty())
        {
            return;
        }

        boolean any = false;

        for (String path : this.channels.keySet())
        {
            if (path == null || !path.startsWith(instancePrefix))
            {
                continue;
            }

            if (bindingId.equals(ModifierKeyframePaths.extractReplayBindingId(path))
                || bindingId.equals(ModifierKeyframePaths.extractPerTargetBindingIdAny(path)))
            {
                any = true;

                break;
            }
        }

        if (!any)
        {
            return;
        }

        this.preNotify(IValueListener.FLAG_UNMERGEABLE);

        Iterator<Map.Entry<String, KeyframeChannel<?>>> iterator = this.channels.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<String, KeyframeChannel<?>> entry = iterator.next();
            String path = entry.getKey();

            if (path == null || !path.startsWith(instancePrefix))
            {
                continue;
            }

            boolean replayCompanion = bindingId.equals(ModifierKeyframePaths.extractReplayBindingId(path));
            boolean phaseExtra = bindingId.equals(ModifierKeyframePaths.extractPerTargetBindingIdAny(path));

            if (!replayCompanion && !phaseExtra)
            {
                continue;
            }

            this.remove(entry.getValue());
            iterator.remove();
        }

        this.postNotify(IValueListener.FLAG_UNMERGEABLE);
    }

    /**
     * Undo/redo safety: channel ids contain {@code '/'} and empty channels are
     * omitted from {@link #toData()}, so a later maps reload can drop a path that
     * a {@code ValueChangeUndo} still points at. Recreate the channel from the
     * undo payload so Ctrl+Z after wiping keys cannot crash.
     */
    public static KeyframeChannel<?> ensureChannelForUndo(
        ValueGroup root,
        DataPath absolutePath,
        BaseType channelData
    )
    {
        if (root == null || absolutePath == null || channelData == null || !channelData.isMap())
        {
            return null;
        }

        MapType map = channelData.asMap();
        String typeKey = map.getString("type");

        if (typeKey == null || typeKey.isEmpty() || !KeyframeFactories.FACTORIES.containsKey(typeKey))
        {
            return null;
        }

        int mapsIndex = -1;

        for (int i = 0; i < absolutePath.size(); i++)
        {
            if ("modifier_keyframes".equals(absolutePath.strings.get(i)))
            {
                mapsIndex = i;

                break;
            }
        }

        if (mapsIndex < 0 || mapsIndex >= absolutePath.size() - 1)
        {
            return null;
        }

        BaseValue mapsValue;

        try
        {
            mapsValue = root.getRecursively(absolutePath.getTo(mapsIndex + 1));
        }
        catch (IllegalStateException ignored)
        {
            return null;
        }

        if (!(mapsValue instanceof ModifierKeyframeMaps maps))
        {
            return null;
        }

        StringBuilder channelPath = new StringBuilder();

        for (int i = mapsIndex + 1; i < absolutePath.size(); i++)
        {
            if (channelPath.length() > 0)
            {
                channelPath.append('/');
            }

            channelPath.append(absolutePath.strings.get(i));
        }

        String path = channelPath.toString();

        if (path.isEmpty())
        {
            return null;
        }

        IKeyframeFactory<?> factory = KeyframeFactories.FACTORIES.get(typeKey);

        return maps.getOrCreate(path, factory);
    }

    public void shift(float tick)
    {
        for (KeyframeChannel<?> channel : this.channels.values())
        {
            channel.moveX(tick);
        }
    }

    @Override
    public BaseType toData()
    {
        MapType data = (MapType) super.toData();

        if (data == null)
        {
            data = new MapType();
        }

        if (!this.activeBanks.isEmpty())
        {
            MapType banks = new MapType();

            for (Map.Entry<String, ModifierKeyframeBank> entry : this.activeBanks.entrySet())
            {
                if (entry.getKey() != null && entry.getValue() != null)
                {
                    banks.putString(entry.getKey(), entry.getValue().pathSegment);
                }
            }

            if (!banks.isEmpty())
            {
                data.put(ACTIVE_BANKS_KEY, banks);
            }
        }

        return data;
    }

    @Override
    public void fromData(BaseType data)
    {
        this.removeAll();
        this.channels.clear();
        this.activeBanks.clear();

        if (!data.isMap())
        {
            return;
        }

        MapType map = data.asMap();

        if (map.has(ACTIVE_BANKS_KEY) && map.get(ACTIVE_BANKS_KEY).isMap())
        {
            MapType banks = map.getMap(ACTIVE_BANKS_KEY);

            for (Map.Entry<String, BaseType> entry : banks)
            {
                if (entry.getValue() != null && entry.getValue().isString())
                {
                    this.activeBanks.put(
                        entry.getKey(),
                        ModifierKeyframeBank.fromPathSegment(entry.getValue().asString())
                    );
                }
            }
        }

        for (Map.Entry<String, BaseType> entry : map)
        {
            String path = entry.getKey();

            if (ACTIVE_BANKS_KEY.equals(path))
            {
                continue;
            }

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
