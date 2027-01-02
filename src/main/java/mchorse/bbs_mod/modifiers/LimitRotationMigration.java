package mchorse.bbs_mod.modifiers;

import mchorse.bbs_mod.cubic.constraints.BoneConstraint;
import mchorse.bbs_mod.cubic.constraints.BoneConstraints;
import mchorse.bbs_mod.cubic.constraints.BoneConstraintsIO;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.forms.forms.utils.ValueBones;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.constraint.LimitRotationModifier;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * Converts the rotation limits that the bones of a model had (and the track {@code constraints}, that keyed them in films and animation states) into
 * Limit Rotation constraints, when the data is loaded. It follows {@link OutlineMigration}: nothing is written back, the old limits and tracks are gone from
 * memory and the next save drops them.
 * <ul>
 *     <li>The bones with the same limits share one constraint.</li>
 *     <li>A track becomes the ones of some constraints that do nothing without keys, so each replay and each state has its own. The bones with the same
 *     limits in every keyframe share one.</li>
 *     <li>A bone that a keyframe said nothing of went back to its own limits. Here the constraint with those is turned off while the track speaks, from the
 *     keyframe on: before, on the way to a keyframe that did say something, they were there for a moment and then gone.</li>
 *     <li>What {@link CompatibleLimits} wrote for 3.0 says the same as the constraints that are already there: it is dropped.</li>
 *     <li>The ids are made from what is in the constraint, so the same data gives always the same ones.</li>
 * </ul>
 */
public final class LimitRotationMigration
{
    /** What the ids of the constraints made here start with. */
    public static final String LEGACY_ID = "legacy_limits_";
    /** The id of the old track. */
    public static final String TRACK = "constraints";
    /** The name of the folder they are in. What shows it translates it ({@code ModifierFolderNames}). */
    public static final String FOLDER = "Rotation limits";

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<String> AXES = List.of("x", "y", "z");
    private static final float NOISE = 0.01F;
    /** Where it is looked between two keyframes whether the track says something of a bone. */
    private static final float[] PROBES = {0.25F, 0.5F, 0.75F, 0.99F};

    private LimitRotationMigration()
    {}

    /** The form reader calls this with every form it has loaded. */
    public static void migrateForm(Form form)
    {
        if (form instanceof ModelForm model)
        {
            CompatibleLimits.forget(model);
            add(model, create(takeLimits(model.bones)));
        }

        /* An animation state keys the properties of the form that owns it */
        for (AnimationState state : form.states.getAllTyped())
        {
            migrateTracks(form, state.properties, state.modifierKeyframes);
        }
    }

    /** The constraints that the data of an old preset of limits stands for. */
    public static List<LimitRotationModifier> fromPreset(MapType preset)
    {
        ValueBones bones = new ValueBones("bones");

        BoneConstraintsIO.read(preset, bones, false);

        List<LimitRotationModifier> modifiers = create(takeLimits(bones));

        modifiers.forEach(Modifier::regenerateInstanceId);

        return modifiers;
    }

    /** Takes the limits out of the bones. The ones that limit nothing go with no trace. */
    private static Map<String, BoneConstraint> takeLimits(ValueBones bones)
    {
        Map<String, BoneConstraint> limits = new TreeMap<>();

        for (BaseValue value : bones.getAll())
        {
            if (value instanceof FormBone bone && !bone.constraints.getOriginalValue().isDefault())
            {
                BoneConstraint limit = bone.constraints.getOriginalValue();

                if (limit.isActive())
                {
                    limits.put(bone.getId(), limit);
                }

                bone.constraints.set(new BoneConstraint());
            }
        }

        return limits;
    }

    /** One for each group of bones with the same limits. */
    private static List<LimitRotationModifier> create(Map<String, BoneConstraint> limits)
    {
        List<LimitRotationModifier> modifiers = new ArrayList<>();

        for (Set<String> group : group(limits.keySet(), (bone) -> limits.get(bone).toData().toString()).values())
        {
            BoneConstraint limit = limits.get(group.iterator().next());
            LimitRotationModifier modifier = create("", group);

            modifier.limitX.set(limit.limitX);
            modifier.limitY.set(limit.limitY);
            modifier.limitZ.set(limit.limitZ);

            for (int i = 0; i < 3; i++)
            {
                modifier.mins.get(i).set(getMin(limit, i));
                modifier.maxs.get(i).set(getMax(limit, i));
            }

            modifiers.add(modifier);
        }

        return modifiers;
    }

    private static LimitRotationModifier create(String kind, Collection<String> bones)
    {
        LimitRotationModifier modifier = new LimitRotationModifier();

        modifier.instanceId.set(getId(kind, bones));
        setBones(modifier, bones);

        return modifier;
    }

    private static String getId(String kind, Collection<String> bones)
    {
        return LEGACY_ID + kind + Integer.toHexString(String.join("\n", new TreeSet<>(bones)).hashCode());
    }

    private static void setBones(LimitRotationModifier modifier, Collection<String> bones)
    {
        Set<String> targets = new HashSet<>();

        bones.forEach((bone) -> targets.add(LimbTarget.boneId(bone)));
        modifier.targetFilter.targets.set(targets);
    }

    private static <K> Map<K, Set<String>> group(Collection<String> bones, Function<String, K> key)
    {
        Map<K, Set<String>> groups = new LinkedHashMap<>();

        for (String bone : new TreeSet<>(bones))
        {
            groups.computeIfAbsent(key.apply(bone), (k) -> new TreeSet<>()).add(bone);
        }

        return groups;
    }

    /** At the end of the list, in their folder. */
    private static void add(ModelForm form, List<LimitRotationModifier> modifiers)
    {
        for (LimitRotationModifier modifier : modifiers)
        {
            if (form.modifiers.findByInstanceId(modifier.instanceId.get()) == null)
            {
                if (form.modifierFolders.find(FOLDER) == null)
                {
                    form.modifierFolders.put(ModifierFolders.Folder.of(FOLDER).withFamily(ModifierFamily.CONSTRAINT));
                }

                modifier.group.set(FOLDER);
                form.modifiers.addModifier(modifier);
            }
        }
    }

    /**
     * Moves the old tracks of a holder (a replay, an animation state) onto constraints of the forms they belonged to.
     *
     * @param root the form the paths of the tracks go from
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void migrateTracks(Form root, FormProperties properties, ModifierKeyframeMaps maps)
    {
        if (root == null || properties == null || maps == null)
        {
            return;
        }

        Map<String, KeyframeChannel> legacy = new TreeMap<>();

        for (Map.Entry<String, KeyframeChannel> entry : properties.properties.entrySet())
        {
            if (OutlineMigration.leafOf(entry.getKey()).equals(TRACK) && entry.getValue().getFactory() == KeyframeFactories.BONE_CONSTRAINTS)
            {
                legacy.put(entry.getKey(), entry.getValue());
            }
        }

        for (Map.Entry<String, KeyframeChannel> entry : legacy.entrySet())
        {
            boolean known = CompatibleLimits.forget(properties, entry.getKey());

            if (known)
            {
                LOGGER.debug("Track {} of rotation limits was written for 3.0", entry.getKey());
            }
            else if (OutlineMigration.resolve(root, OutlineMigration.prefixOf(entry.getKey())) instanceof ModelForm model)
            {
                migrateTrack(root, model, entry.getValue(), maps);
            }
            else
            {
                LOGGER.warn("Track {} of rotation limits dropped: the form it belonged to is not a model form", entry.getKey());
            }

            properties.properties.remove(entry.getKey());
            properties.remove(entry.getValue());
        }
    }

    private static void migrateTrack(Form root, ModelForm form, KeyframeChannel<BoneConstraints> track, ModifierKeyframeMaps maps)
    {
        Set<String> bones = new TreeSet<>();

        for (Keyframe<BoneConstraints> keyframe : track.getKeyframes())
        {
            bones.addAll(keyframe.getValue().getKeys());
        }

        /* Before anything is read between keyframes, which writes in them */
        Map<String, List<BoneConstraint>> limits = new HashMap<>();

        for (String bone : bones)
        {
            limits.put(bone, track.getKeyframes().stream().map((keyframe) -> getLimit(keyframe.getValue(), bone)).toList());
        }

        for (Set<String> group : group(bones, (bone) -> limits.get(bone).stream().map((limit) -> limit.toData().toString()).toList()).values())
        {
            List<BoneConstraint> values = limits.get(group.iterator().next());

            if (values.stream().anyMatch(BoneConstraint::isActive))
            {
                LimitRotationModifier modifier = create("track_", group);

                add(form, List.of(modifier));
                modifier = (LimitRotationModifier) form.modifiers.findByInstanceId(modifier.instanceId.get());
                claim(root, form, modifier);
                writeLimits(track, values, modifier, maps);
            }
        }

        for (Modifier modifier : List.copyOf(form.modifiers.getAllTyped()))
        {
            if (modifier instanceof LimitRotationModifier own && isOwnLimit(own))
            {
                rest(root, form, own, bones, track, maps);
            }
        }
    }

    private static BoneConstraint getLimit(BoneConstraints value, String bone)
    {
        BoneConstraint limit = value.controls.get(bone);

        return limit == null ? new BoneConstraint() : limit.copy();
    }

    /** Whether it has the limits that the bones of a form had, and not the ones of a track. */
    private static boolean isOwnLimit(LimitRotationModifier modifier)
    {
        String id = modifier.instanceId.get();

        return id.startsWith(LEGACY_ID) && !id.startsWith(LEGACY_ID + "track_");
    }

    /** Only the axes that are limited at some moment get tracks. */
    private static void writeLimits(KeyframeChannel<BoneConstraints> track, List<BoneConstraint> values, LimitRotationModifier modifier, ModifierKeyframeMaps maps)
    {
        for (int i = 0; i < 3; i++)
        {
            int axis = i;

            if (values.stream().anyMatch((limit) -> isLimited(limit, axis)))
            {
                copy(track, maps, modifier, "limit_" + AXES.get(i), KeyframeFactories.BOOLEAN, (index) -> isLimited(values.get(index), axis));
                copy(track, maps, modifier, "min_" + AXES.get(i), KeyframeFactories.FLOAT, (index) -> getMin(values.get(index), axis));
                copy(track, maps, modifier, "max_" + AXES.get(i), KeyframeFactories.FLOAT, (index) -> getMax(values.get(index), axis));
            }
        }
    }

    private static boolean isLimited(BoneConstraint limit, int axis)
    {
        return axis == 0 ? limit.limitX : axis == 1 ? limit.limitY : limit.limitZ;
    }

    private static float getMin(BoneConstraint limit, int axis)
    {
        return axis == 0 ? limit.minX : axis == 1 ? limit.minY : limit.minZ;
    }

    private static float getMax(BoneConstraint limit, int axis)
    {
        return axis == 0 ? limit.maxX : axis == 1 ? limit.maxY : limit.maxZ;
    }

    private static <T> KeyframeChannel<T> getChannel(ModifierKeyframeMaps maps, LimitRotationModifier modifier, String param, IKeyframeFactory<T> factory)
    {
        @SuppressWarnings("unchecked")
        KeyframeChannel<T> channel = (KeyframeChannel<T>) maps.getOrCreate(ModifierKeyframePaths.path(modifier.instanceId.get(), param), factory);

        return channel;
    }

    private static <T> void copy(
        KeyframeChannel<BoneConstraints> track, ModifierKeyframeMaps maps, LimitRotationModifier modifier, String param, IKeyframeFactory<T> factory, Function<Integer, T> value
    )
    {
        KeyframeChannel<T> channel = getChannel(maps, modifier, param, factory);

        for (int i = 0; channel != null && i < track.getKeyframes().size(); i++)
        {
            Keyframe<BoneConstraints> source = track.get(i);
            Keyframe<T> keyframe = new Keyframe<>(source.getId(), factory, source.getTick(), value.apply(i));

            keyframe.setDuration(source.getDuration());
            keyframe.getInterpolation().copy(source.getInterpolation());
            keyframe.curves.copy(source.curves);

            /* What is not a number has no handles to curve by: it went through the keyframes as the other one does */
            if (source.getInterpolation().has(Interpolations.BEZIER))
            {
                keyframe.getInterpolation().setInterp(Interpolations.HERMITE);
            }

            channel.add(keyframe);
        }
    }

    /** Turns the own limits of the bones of a track off while it says something of them. */
    private static void rest(Form root, ModelForm form, LimitRotationModifier own, Set<String> bones, KeyframeChannel<BoneConstraints> track, ModifierKeyframeMaps maps)
    {
        Set<String> limited = new TreeSet<>(bones);

        limited.removeIf((bone) -> !own.targetFilter.targets.get().contains(LimbTarget.boneId(bone)));

        for (Map.Entry<List<Boolean>, Set<String>> group : group(limited, (bone) -> getRests(track, bone)).entrySet())
        {
            LimitRotationModifier modifier = split(root, form, own, group.getValue());
            KeyframeChannel<Boolean> channel = getChannel(maps, modifier, "enabled", KeyframeFactories.BOOLEAN);
            List<Boolean> rests = group.getKey();
            float first = track.get(0).getTick();

            if (channel != null)
            {
                if (first > 0F && !rests.get(0).equals(rests.get(1)))
                {
                    channel.insert(first - 1F, rests.get(0));
                }

                for (int i = 1; i < rests.size(); i++)
                {
                    if (i == 1 || !rests.get(i).equals(rests.get(i - 1)))
                    {
                        channel.insert(track.get(i - 1).getTick(), rests.get(i));
                    }
                }
            }
        }
    }

    /** Whether the track says nothing of a bone before its first keyframe, and from each keyframe to the next one. */
    private static List<Boolean> getRests(KeyframeChannel<BoneConstraints> track, String bone)
    {
        List<Keyframe<BoneConstraints>> keyframes = track.getKeyframes();
        List<Boolean> rests = new ArrayList<>();

        rests.add(saysNothing(getLimit(keyframes.get(0).getValue(), bone)));

        for (int i = 0; i + 1 < keyframes.size(); i++)
        {
            float tick = keyframes.get(i).getTick();
            float length = keyframes.get(i + 1).getTick() - tick;
            boolean rest = true;

            for (float probe : PROBES)
            {
                rest &= saysNothing(getLimit(track.interpolate(tick + length * probe), bone));
            }

            rests.add(rest);
        }

        rests.add(saysNothing(getLimit(keyframes.get(keyframes.size() - 1).getValue(), bone)));

        return rests;
    }

    /** Whether it is the one of a bone that is not in the keyframes. Some easings give that back with the noise of their maths. */
    private static boolean saysNothing(BoneConstraint limit)
    {
        boolean nothing = !limit.isActive();

        for (int i = 0; i < 3; i++)
        {
            nothing &= Math.abs(getMin(limit, i) - BoneConstraint.DEFAULT_MIN) < NOISE && Math.abs(getMax(limit, i) - BoneConstraint.DEFAULT_MAX) < NOISE;
        }

        return nothing;
    }

    /** A constraint with only some of the bones of another one, which keeps the rest. What the states keyed on the first one goes to both. */
    private static LimitRotationModifier split(Form root, ModelForm form, LimitRotationModifier own, Set<String> bones)
    {
        LimitRotationModifier taken = own;

        if (own.targetFilter.targets.get().size() > bones.size())
        {
            Set<String> left = new HashSet<>(own.targetFilter.targets.get());

            taken = new LimitRotationModifier();
            taken.fromData(own.toData());
            taken.instanceId.set(getId("", bones));
            setBones(taken, bones);
            left.removeAll(taken.targetFilter.targets.get());
            own.targetFilter.targets.set(left);
            form.modifiers.addModifier(taken);
            claim(root, form, taken);

            for (Form at = form; at != null; at = at == root ? null : at.getParentForm())
            {
                for (AnimationState state : at.states.getAllTyped())
                {
                    copyChannels(state.modifierKeyframes, own.instanceId.get(), taken.instanceId.get());
                }
            }
        }
        else
        {
            claim(root, form, taken);
        }

        return taken;
    }

    private static List<String> getPaths(ModifierKeyframeMaps maps, String instance)
    {
        List<String> paths = new ArrayList<>();

        maps.forEachPath(paths::add);
        paths.removeIf((path) -> !path.startsWith(ModifierKeyframePaths.instancePrefix(instance)));

        return paths;
    }

    private static String rename(String path, String from, String to)
    {
        return ModifierKeyframePaths.instancePrefix(to) + path.substring(ModifierKeyframePaths.instancePrefix(from).length());
    }

    private static void copyChannels(ModifierKeyframeMaps maps, String from, String to)
    {
        for (String path : getPaths(maps, from))
        {
            KeyframeChannel<?> source = maps.get(path);
            KeyframeChannel<?> channel = source == null ? null : maps.getOrCreate(rename(path, from, to), source.getFactory());

            if (channel != null)
            {
                channel.fromData(source.toData());
            }
        }
    }

    /**
     * Two forms of a tree that are the same give the same ids, and the keys of one of them would be of both. The one that is going to be keyed gets another
     * id, with the keys it has in the states that only know this form.
     */
    private static void claim(Form root, ModelForm form, LimitRotationModifier modifier)
    {
        String id = modifier.instanceId.get();

        if (count(root, id) < 2)
        {
            return;
        }

        String free = id;

        for (int i = 2; count(root, free) > 0; i++)
        {
            free = id + "_" + i;
        }

        for (Form at = form; at != null && count(at, id) < 2; at = at == root ? null : at.getParentForm())
        {
            for (AnimationState state : at.states.getAllTyped())
            {
                Map<String, String> renames = new LinkedHashMap<>();

                for (String path : getPaths(state.modifierKeyframes, id))
                {
                    renames.put(path, rename(path, id, free));
                }

                state.modifierKeyframes.renameChannels(renames);
            }
        }

        modifier.instanceId.set(free);
    }

    /** How many modifiers of a tree have an id. */
    private static int count(Form form, String id)
    {
        int count = form.modifiers.findByInstanceId(id) == null ? 0 : 1;

        for (BodyPart part : form.parts.getAllTyped())
        {
            count += part.getForm() == null ? 0 : count(part.getForm(), id);
        }

        return count;
    }
}
