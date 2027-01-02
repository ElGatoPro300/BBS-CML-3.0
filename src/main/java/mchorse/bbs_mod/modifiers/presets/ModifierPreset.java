package mchorse.bbs_mod.modifiers.presets;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.model.UnknownModifier;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * A preset of modifiers: some modifiers of a stack, as they are, with their keys, field expressions, folders and the fold of their
 * tracks (see modifier-presets-blueprint.md). Zero-UI: it reads and writes the values it is given.
 *
 * <p>The format keeps the instance ids the modifiers had; {@link #apply} gives each modifier a new one and renames with it everything that
 * carried the old one (the paths of its channels and expressions, its fold keys, the anchors of its order). What the modifiers point at
 * outside the preset (a replay, a limb, a variable) is kept as it was: whoever shows the modifier marks what is missing.</p>
 */
public final class ModifierPreset
{
    public static final int VERSION = 1;

    private static final String KEY_VERSION = "version";
    private static final String KEY_KIND = "kind";
    private static final String KEY_MODIFIERS = "modifiers";
    private static final String KEY_FOLDERS = "folders";
    private static final String KEY_CHANNELS = "channels";
    private static final String KEY_EXPRESSIONS = "expressions";
    private static final String KEY_FOLDS = "folds";

    /** Why a modifier of a preset did not go in. */
    public enum Reason
    {
        /** Its type does not belong in this kind of stack, or is not registered where the preset is applied. */
        UNSUPPORTED_TYPE
    }

    /**
     * A modifier that did not go in.
     *
     * @param type the id of its type
     * @param name the name it had, or an empty text
     */
    public record Skipped(String type, String name, Reason reason)
    {
    }

    /**
     * What an apply did.
     *
     * @param added   the modifiers that went in, in order, with their new ids
     * @param skipped the ones that did not
     */
    public record Result(List<Modifier> added, List<Skipped> skipped)
    {
    }

    private ModifierPreset()
    {}

    /**
     * Makes the data of a preset out of some modifiers of a stack.
     *
     * @param chosen  the modifiers to keep, in any order; the order of the stack is the one of the preset
     * @param folders the folders of the side the stack is on, or {@code null}
     * @param maps    the keys of the host of the stack, or {@code null}
     * @param layout  where the folds of the tracks are kept, or {@code null}
     */
    public static MapType capture(ModifierStack stack, Collection<Modifier> chosen, ModifierFolders folders, ModifierKeyframeMaps maps, ValueEditorLayout layout)
    {
        Set<Modifier> picked = new HashSet<>(chosen);
        List<Modifier> ordered = new ArrayList<>();

        for (Modifier modifier : stack.getAllTyped())
        {
            if (picked.contains(modifier))
            {
                ordered.add(modifier);
            }
        }

        return capture(stack.getKind(), ordered, folders, maps, layout);
    }

    /**
     * The same for modifiers that are not all in one stack (the form and the film side of a timeline), in the order they are given and
     * as saved from a stack of {@code kind}.
     */
    public static MapType capture(ModifierStackKind kind, List<Modifier> ordered, ModifierFolders folders, ModifierKeyframeMaps maps, ValueEditorLayout layout)
    {
        MapType preset = new MapType();
        ListType modifiers = new ListType();
        MapType channels = new MapType();
        MapType expressions = new MapType();
        MapType folds = new MapType();
        List<String> groups = new ArrayList<>();

        for (Modifier modifier : ordered)
        {
            modifiers.add(ModifierRegistry.INSTANCE.toData(modifier).copy());

            String group = modifier.group.get();

            if (!group.isEmpty() && !groups.contains(group))
            {
                groups.add(group);
            }

            captureTracks(modifier.instanceId.get(), maps, layout, channels, expressions, folds);
        }

        preset.putInt(KEY_VERSION, VERSION);
        preset.putString(KEY_KIND, kind.name().toLowerCase());
        preset.put(KEY_MODIFIERS, modifiers);
        preset.put(KEY_FOLDERS, foldersData(groups, folders));

        if (!channels.isEmpty())
        {
            preset.put(KEY_CHANNELS, channels);
        }

        if (!expressions.isEmpty())
        {
            preset.put(KEY_EXPRESSIONS, expressions);
        }

        if (!folds.isEmpty())
        {
            preset.put(KEY_FOLDS, folds);
        }

        return preset;
    }

    /**
     * Whether some data is a preset of modifiers this version can read: a file of another preset type, one that is not a preset at all, or
     * one saved by a newer version is not.
     */
    public static boolean isPreset(MapType data)
    {
        return data != null
            && data.has(KEY_MODIFIERS) && data.get(KEY_MODIFIERS).isList()
            && data.has(KEY_VERSION) && data.getInt(KEY_VERSION) >= 1 && data.getInt(KEY_VERSION) <= VERSION;
    }

    /** @return the name of the kind of stack a preset was saved from ({@code form}, {@code replay}, {@code state}, {@code clip}), or an empty text */
    public static String kindOf(MapType preset)
    {
        return preset == null ? "" : preset.getString(KEY_KIND, "");
    }

    /**
     * Puts the modifiers of a preset into a stack.
     *
     * @param index   where they go in (the end when it is out of range)
     * @param folders the folders of the side the stack is on, or {@code null}: the folders the preset names that are not there are added
     * @param maps    where the keys and field expressions go, or {@code null}
     * @param layout  where the folds of the tracks go, or {@code null}
     */
    public static Result apply(MapType preset, ModifierStack stack, int index, ModifierFolders folders, ModifierKeyframeMaps maps, ValueEditorLayout layout)
    {
        return apply(preset, stack, index, folders, maps, layout, null);
    }

    /**
     * The same, taking only the types a filter lets through besides the ones the stack accepts (the Add menu of a host offers fewer
     * types than its stack takes: the Clip workspace needs clip support).
     *
     * @param typeFilter {@code null} for every type the stack accepts
     */
    public static Result apply(MapType preset, ModifierStack stack, int index, ModifierFolders folders, ModifierKeyframeMaps maps, ValueEditorLayout layout, Predicate<IModifierType> typeFilter)
    {
        List<Skipped> skipped = new ArrayList<>();
        List<Modifier> kept = new ArrayList<>();
        List<String> oldIds = new ArrayList<>();
        Map<String, String> renames = new LinkedHashMap<>();

        if (preset == null || !preset.has(KEY_MODIFIERS) || !preset.get(KEY_MODIFIERS).isList())
        {
            return new Result(new ArrayList<>(), skipped);
        }

        for (BaseType element : preset.getList(KEY_MODIFIERS))
        {
            if (!element.isMap())
            {
                continue;
            }

            Modifier modifier = read(element.asMap());

            /* A type that is not registered here keeps its data, as a stack keeps one it loads; the stack decides whether it takes it */
            IModifierType type = ModifierRegistry.INSTANCE.getData(modifier);

            if (!stack.accepts(modifier) || typeFilter != null && type != null && !typeFilter.test(type))
            {
                skipped.add(new Skipped(modifier.getType().toString(), modifier.names.get(), Reason.UNSUPPORTED_TYPE));

                continue;
            }

            /* A clip has no constraints, nor a place to see them */
            if (!ModifierUiCategory.CONSTRAINT.availableIn(stack.getKind()))
            {
                modifier.setFamily(ModifierFamily.MODIFIER);
            }

            String oldId = modifier.instanceId.get();
            String newId = UUID.randomUUID().toString();

            /* A preset that holds one id twice (a hand-made file) keeps the first of them: the copies are told apart by the new ids */
            renames.putIfAbsent(oldId, newId);
            oldIds.add(oldId);
            modifier.instanceId.set(newId);
            kept.add(modifier);
        }

        for (Modifier modifier : kept)
        {
            /* The anchors of the order point at another modifier by id: one that came along is followed, any other one is let go */
            modifier.runsBefore.set(renames.getOrDefault(modifier.runsBefore.get(), ""));
            modifier.runsAfter.set(renames.getOrDefault(modifier.runsAfter.get(), ""));
        }

        if (folders != null)
        {
            folders.putMissing(ownFolders(usedFolders(preset, kept), kept, stack, folders));
        }

        List<Modifier> added = stack.addModifiers(index, kept);

        /* A modifier the stack did not take (it was there already) leaves its tracks out as well */
        Map<String, String> taken = new LinkedHashMap<>();

        for (int i = 0; i < kept.size(); i++)
        {
            if (added.contains(kept.get(i)))
            {
                taken.put(oldIds.get(i), kept.get(i).instanceId.get());
            }
        }

        applyTracks(preset, taken, maps, layout);

        return new Result(added, skipped);
    }

    /* -------------------------------------------------------------------
     * Capture
     * ------------------------------------------------------------------- */

    private static void captureTracks(String instanceId, ModifierKeyframeMaps maps, ValueEditorLayout layout, MapType channels, MapType expressions, MapType folds)
    {
        String prefix = ModifierKeyframePaths.instancePrefix(instanceId);

        if (maps != null && !prefix.isEmpty())
        {
            List<String> paths = new ArrayList<>();

            maps.forEachPath(paths::add);
            Collections.sort(paths);

            for (String path : paths)
            {
                KeyframeChannel<?> channel = maps.get(path);

                if (path.startsWith(prefix) && channel != null && !channel.isEmpty())
                {
                    channels.put(path, channel.toData());
                }
            }

            for (String path : maps.expressionPaths())
            {
                if (path.startsWith(prefix))
                {
                    expressions.putString(path, maps.getExpression(path));
                }
            }
        }

        if (layout != null)
        {
            for (Map.Entry<String, Boolean> entry : layout.getModifierTrackFoldsOf(ModifiersConstants.modifierTrackFoldKey(instanceId)).entrySet())
            {
                folds.putBool(entry.getKey(), entry.getValue());
            }
        }
    }

    /** The folders the preset names, as the stack side has them (a name with no folder there is a plain one), without their anchors. */
    private static ListType foldersData(List<String> groups, ModifierFolders folders)
    {
        ModifierFolders copy = new ModifierFolders(KEY_FOLDERS);

        for (String group : groups)
        {
            ModifierFolders.Folder folder = folders == null ? null : folders.find(group);

            copy.put((folder == null ? ModifierFolders.Folder.of(group) : folder).withAnchors("", ""));
        }

        return (ListType) copy.toData();
    }

    /* -------------------------------------------------------------------
     * Apply
     * ------------------------------------------------------------------- */

    private static Modifier read(MapType data)
    {
        try
        {
            return ModifierRegistry.INSTANCE.fromData(data.copy().asMap());
        }
        catch (Exception e)
        {
            Modifier fallback = new UnknownModifier(Link.create(data.getString(ModifierRegistry.INSTANCE.getTypeKey())));

            fallback.fromData(data.copy());

            return fallback;
        }
    }

    /**
     * The folders of a preset ready for the stack. A folder holds modifiers or constraints, never both, so one with the name of a folder of
     * the other family gets another name, and its modifiers with it.
     */
    private static List<ModifierFolders.Folder> ownFolders(List<ModifierFolders.Folder> used, List<Modifier> kept, ModifierStack stack, ModifierFolders folders)
    {
        List<ModifierFolders.Folder> own = new ArrayList<>();

        for (ModifierFolders.Folder folder : used)
        {
            List<Modifier> members = kept.stream().filter((modifier) -> modifier.group.get().equals(folder.name())).toList();
            ModifierFamily family = ModifierFamily.of(members.get(0));
            String name = folder.name();

            for (int i = 2; isOfOther(name, family, stack, folders); i++)
            {
                name = folder.name() + " " + i;
            }

            for (Modifier member : members)
            {
                member.group.set(name);
            }

            own.add(folder.withName(name).withFamily(family));
        }

        return own;
    }

    private static boolean isOfOther(String name, ModifierFamily family, ModifierStack stack, ModifierFolders folders)
    {
        for (Modifier modifier : stack.getAllTyped())
        {
            if (modifier.group.get().equals(name))
            {
                return !family.has(modifier);
            }
        }

        ModifierFolders.Folder folder = folders.find(name);

        return folder != null && folder.family() != family;
    }

    private static List<ModifierFolders.Folder> usedFolders(MapType preset, List<Modifier> kept)
    {
        Set<String> names = new HashSet<>();

        for (Modifier modifier : kept)
        {
            if (!modifier.group.get().isEmpty())
            {
                names.add(modifier.group.get());
            }
        }

        ModifierFolders saved = new ModifierFolders(KEY_FOLDERS);

        if (preset.has(KEY_FOLDERS))
        {
            saved.fromData(preset.get(KEY_FOLDERS));
        }

        List<ModifierFolders.Folder> used = new ArrayList<>();

        for (ModifierFolders.Folder folder : saved.get())
        {
            if (names.contains(folder.name()))
            {
                used.add(folder.withAnchors("", ""));
                names.remove(folder.name());
            }
        }

        /* A modifier in a folder the preset has no entry for still gets a plain folder, so the name does not point at nothing */
        for (String name : names)
        {
            used.add(ModifierFolders.Folder.of(name));
        }

        return used;
    }

    private static void applyTracks(MapType preset, Map<String, String> renames, ModifierKeyframeMaps maps, ValueEditorLayout layout)
    {
        if (maps != null)
        {
            Map<String, MapType> channels = new LinkedHashMap<>();
            Map<String, String> expressions = new HashMap<>();

            if (preset.has(KEY_CHANNELS) && preset.get(KEY_CHANNELS).isMap())
            {
                for (Map.Entry<String, BaseType> entry : preset.getMap(KEY_CHANNELS))
                {
                    String path = renamedPath(entry.getKey(), renames);

                    if (path != null && entry.getValue().isMap())
                    {
                        channels.put(path, entry.getValue().asMap());
                    }
                }
            }

            if (preset.has(KEY_EXPRESSIONS) && preset.get(KEY_EXPRESSIONS).isMap())
            {
                for (Map.Entry<String, BaseType> entry : preset.getMap(KEY_EXPRESSIONS))
                {
                    String path = renamedPath(entry.getKey(), renames);

                    if (path != null && entry.getValue().isString())
                    {
                        expressions.put(path, entry.getValue().asString());
                    }
                }
            }

            maps.importChannels(channels, expressions);
        }

        if (layout != null && preset.has(KEY_FOLDS) && preset.get(KEY_FOLDS).isMap())
        {
            Map<String, Boolean> folds = new LinkedHashMap<>();

            MapType saved = preset.getMap(KEY_FOLDS);

            for (String old : saved.keys())
            {
                String key = renamedFoldKey(old, renames);

                if (key != null)
                {
                    folds.put(key, saved.getBool(old));
                }
            }

            layout.setModifierTrackFolds(folds);
        }
    }

    /** The path with the id of its instance changed, or {@code null} when the instance did not come in. */
    private static String renamedPath(String path, Map<String, String> renames)
    {
        String oldId = ModifierKeyframePaths.extractInstanceId(path);
        String newId = renames.get(oldId);

        if (newId == null)
        {
            return null;
        }

        return ModifierKeyframePaths.instancePrefix(newId) + path.substring(ModifierKeyframePaths.instancePrefix(oldId).length());
    }

    /** A fold key is the id of the instance, or the id and a suffix after a slash. */
    private static String renamedFoldKey(String key, Map<String, String> renames)
    {
        for (Map.Entry<String, String> entry : renames.entrySet())
        {
            if (key.equals(entry.getKey()))
            {
                return entry.getValue();
            }

            if (key.startsWith(entry.getKey() + "/"))
            {
                return entry.getValue() + key.substring(entry.getKey().length());
            }
        }

        return null;
    }
}
