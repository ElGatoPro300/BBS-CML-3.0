package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.variables.FilmVariablesLookup;
import mchorse.bbs_mod.modifiers.math.FieldExpression;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;

/**
 * Stores per-modifier-instance keyframe channels keyed by canonical path strings
 * (see {@link ModifierKeyframePaths}) and the field expressions of the parameters.
 *
 * <p>Extends {@link ValueGroup} so that the standard {@code toData} / {@code fromData}
 * round-trip delegates to each registered {@link KeyframeChannel}.
 *
 * <p>Empty channels are skipped during serialization ({@link #canPersist}) so the
 * persisted data stays compact when the user has not yet keyed a parameter.
 */
public class ModifierKeyframeMaps extends ValueGroup
{
    /** Read only: which bank each instance played before the compact bank was removed. */
    private static final String LEGACY_ACTIVE_BANKS_KEY = "__active_banks";
    private static final String EXPRESSIONS_KEY = "__expressions";

    /* Raw channel map for O(1) lookup; mirrors ValueGroup children for I/O */
    private final Map<String, KeyframeChannel<?>> channels = new HashMap<>();
    private ModifierOverrides evaluationOverrides;
    /**
     * Field expressions by canonical channel path: the text of a numeric parameter that follows the variables of the timeline
     * ({@code 16 + bbs.global.x}). Sparse: written only when not empty, and a parameter with one ignores its keys (D-V21).
     */
    private final Map<String, String> expressions = new HashMap<>();
    /** The parsed expressions by text (not saved): parsing is the costly part, so a text is parsed once. */
    private final Map<String, FieldExpression> parsedExpressions = new HashMap<>();
    /** What the expressions could not do since the last {@link #clearExpressionIssues()}: invalid texts and variables not found. */
    private final Set<String> expressionIssues = new LinkedHashSet<>();
    /** The variables of the timeline as the host of these maps sees them, by tick; {@code null} when it has none. */
    private DoubleFunction<FilmVariablesLookup> variables;

    public ModifierKeyframeMaps(String id)
    {
        super(id);
    }

    /* -------------------------------------------------------------------
     * Field expressions
     * ------------------------------------------------------------------- */

    /** The expression of the parameter on that canonical path, or an empty string when it has none. */
    public String getExpression(String path)
    {
        String text = path == null ? null : this.expressions.get(path);

        return text == null ? "" : text;
    }

    /** The texts of every field expression of these maps (for the scan that tells where a variable is named). */
    public List<String> expressionTexts()
    {
        return new ArrayList<>(this.expressions.values());
    }

    /** The canonical paths that have a field expression. */
    public List<String> expressionPaths()
    {
        return new ArrayList<>(this.expressions.keySet());
    }

    public boolean hasExpression(String path)
    {
        return path != null && this.expressions.containsKey(path);
    }

    /**
     * Sets the expression of a parameter; an empty (or blank) text removes it and the parameter goes back to its number and its
     * keys. One undo step for the whole change.
     */
    public void setExpression(String path, String text)
    {
        if (path == null || path.isEmpty())
        {
            return;
        }

        String value = text == null ? "" : text.trim();

        if (value.equals(this.getExpression(path)))
        {
            return;
        }

        this.preNotify(0);

        if (value.isEmpty())
        {
            this.expressions.remove(path);
        }
        else
        {
            this.expressions.put(path, value);
        }

        this.postNotify(0);
    }

    /**
     * Wires the variables of the timeline of the host of these maps: for a tick (film tick with its fraction) the lookup the
     * expressions read. The film gives its replays their own local tracks and the global ones of the film.
     */
    public void setVariables(DoubleFunction<FilmVariablesLookup> variables)
    {
        this.variables = variables;
    }

    /**
     * The value of an expression at a tick: the text parsed once, the variables of the host read at that tick. An invalid text
     * and the variables that cannot be read give 0 and are noted in {@link #getExpressionIssues()}; nothing is thrown.
     */
    public double evaluateExpression(String text, double tick)
    {
        FieldExpression expression = this.parsedExpressions.computeIfAbsent(text, FieldExpression::new);
        FilmVariablesLookup lookup = this.variablesAt(tick);

        if (!expression.isValid())
        {
            this.expressionIssues.add(text);

            return 0D;
        }

        double value = expression.evaluate(lookup, tick);

        this.expressionIssues.addAll(lookup.missing());

        return value;
    }

    /**
     * The variables of the timeline as the host of these maps sees them at a tick: the lookup every formula of the host reads
     * (field expressions, the rules of the Variables modifiers). A host with no variables gives {@link FilmVariablesLookup#NONE}.
     */
    public FilmVariablesLookup variablesAt(double tick)
    {
        return this.variables == null ? FilmVariablesLookup.NONE : this.variables.apply(tick);
    }

    /** Notes names a formula of the host asked for that could not be read; they join {@link #getExpressionIssues()}. */
    public void noteVariableIssues(Collection<String> names)
    {
        this.expressionIssues.addAll(names);
    }

    /**
     * What the formulas of this host could not do since the last {@link #clearExpressionIssues()}: the invalid field expressions
     * and the timeline variables that could not be read (a track that does not exist, a local with no host, a global with no film).
     */
    public Set<String> getExpressionIssues()
    {
        return Set.copyOf(this.expressionIssues);
    }

    public void clearExpressionIssues()
    {
        this.expressionIssues.clear();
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

    /** Whether a parameter can have another value at another tick: it follows an expression, or it has more than one key. */
    public boolean varies(String path)
    {
        KeyframeChannel<?> channel = this.get(path);

        return this.hasExpression(path) || channel != null && channel.getKeyframes().size() > 1;
    }

    /** Whether something other than the stored value decides a parameter. */
    public boolean decides(String path)
    {
        KeyframeChannel<?> channel = this.get(path);

        return this.hasExpression(path) || channel != null && !channel.isEmpty();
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

        boolean hadChannel = false;

        for (String path : this.channels.keySet())
        {
            if (path != null && path.startsWith(prefix))
            {
                hadChannel = true;

                break;
            }
        }

        if (!hadChannel)
        {
            return;
        }

        /* Snapshot whole maps so Ctrl+Z after remove/clear restores keys */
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
     * Puts channels in from their data, and field expressions, as one undoable step. A channel that is on a path already replaces it; one
     * of a type that is not known is skipped.
     *
     * @param channelData  the data of each channel ({@link KeyframeChannel#toData}) by the path it goes on
     * @param newExpressions the text of each field expression by its canonical path
     */
    public void importChannels(Map<String, MapType> channelData, Map<String, String> newExpressions)
    {
        if ((channelData == null || channelData.isEmpty()) && (newExpressions == null || newExpressions.isEmpty()))
        {
            return;
        }

        this.preNotify(IValueListener.FLAG_UNMERGEABLE);

        if (channelData != null)
        {
            for (Map.Entry<String, MapType> entry : channelData.entrySet())
            {
                String path = entry.getKey();
                MapType map = entry.getValue();

                if (path == null || path.isEmpty() || map == null || !KeyframeFactories.FACTORIES.containsKey(map.getString("type")))
                {
                    continue;
                }

                KeyframeChannel<?> channel = new KeyframeChannel<>(path, null);

                channel.fromData(map.copy());

                if (channel.getFactory() == null)
                {
                    continue;
                }

                KeyframeChannel<?> existing = this.channels.get(path);

                if (existing != null)
                {
                    this.remove(existing);
                }

                this.channels.put(path, channel);
                this.add(channel);
            }
        }

        if (newExpressions != null)
        {
            for (Map.Entry<String, String> entry : newExpressions.entrySet())
            {
                if (entry.getKey() != null && !entry.getKey().isEmpty() && entry.getValue() != null && !entry.getValue().trim().isEmpty())
                {
                    this.expressions.put(entry.getKey(), entry.getValue().trim());
                }
            }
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

        if (!this.expressions.isEmpty())
        {
            MapType expressions = new MapType();

            for (Map.Entry<String, String> entry : this.expressions.entrySet())
            {
                expressions.putString(entry.getKey(), entry.getValue());
            }

            data.put(EXPRESSIONS_KEY, expressions);
        }

        return data;
    }

    @Override
    public void fromData(BaseType data)
    {
        this.removeAll();
        this.channels.clear();
        this.expressions.clear();

        if (!data.isMap())
        {
            return;
        }

        MapType map = data.asMap();

        Set<String> compactInstances = legacyCompactInstances(map);

        if (map.has(EXPRESSIONS_KEY) && map.get(EXPRESSIONS_KEY).isMap())
        {
            for (Map.Entry<String, BaseType> entry : map.getMap(EXPRESSIONS_KEY))
            {
                String path = migratedPath(entry.getKey(), compactInstances);

                if (path != null && entry.getValue() != null && entry.getValue().isString() && !entry.getValue().asString().trim().isEmpty())
                {
                    this.expressions.put(path, entry.getValue().asString());
                }
            }
        }

        Map<String, MapType> loaded = new LinkedHashMap<>();

        for (Map.Entry<String, BaseType> entry : map)
        {
            String key = entry.getKey();
            String path = migratedPath(key, compactInstances);

            if (path == null || LEGACY_ACTIVE_BANKS_KEY.equals(key) || EXPRESSIONS_KEY.equals(key) || !entry.getValue().isMap())
            {
                continue;
            }

            /* A channel the compact bank played replaces the one of the expanded bank it moves onto */
            if (!loaded.containsKey(path) || !key.equals(path))
            {
                loaded.put(path, entry.getValue().asMap());
            }
        }

        for (Map.Entry<String, MapType> entry : loaded.entrySet())
        {
            String path = entry.getKey();
            MapType channelMap = entry.getValue();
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
     * The instances whose keys played from the compact bank, from a save made while that bank existed: their channels move to the
     * expanded bank when they are read. The other instances played the expanded bank, so their compact channels were never seen.
     */
    private static Set<String> legacyCompactInstances(MapType map)
    {
        Set<String> instances = new HashSet<>();

        if (map.has(LEGACY_ACTIVE_BANKS_KEY) && map.get(LEGACY_ACTIVE_BANKS_KEY).isMap())
        {
            for (Map.Entry<String, BaseType> entry : map.getMap(LEGACY_ACTIVE_BANKS_KEY))
            {
                if (entry.getValue() != null && entry.getValue().isString()
                    && ModifierKeyframePaths.LEGACY_COMPACT_SEGMENT.equals(entry.getValue().asString()))
                {
                    instances.add(entry.getKey());
                }
            }
        }

        return instances;
    }

    /**
     * The path a saved path is read at: the same one, the expanded path of a compact channel whose instance played the compact
     * bank, or {@code null} for a compact channel that was never played (dropped).
     */
    private static String migratedPath(String path, Set<String> compactInstances)
    {
        String instanceId = ModifierKeyframePaths.extractInstanceId(path);
        String compact = ModifierKeyframePaths.instancePrefix(instanceId) + ModifierKeyframePaths.LEGACY_COMPACT_SEGMENT + "/";

        if (instanceId.isEmpty() || !path.startsWith(compact))
        {
            return path;
        }

        return compactInstances.contains(instanceId) ? ModifierKeyframePaths.bankPrefix(instanceId) + path.substring(compact.length()) : null;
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
