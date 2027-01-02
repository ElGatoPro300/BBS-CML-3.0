package mchorse.bbs_mod.modifiers;

import mchorse.bbs_mod.cubic.constraints.BoneConstraint;
import mchorse.bbs_mod.cubic.constraints.BoneConstraints;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraint;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraints;
import mchorse.bbs_mod.modifiers.constraint.LimitRotationGoal;
import mchorse.bbs_mod.modifiers.constraint.LimitRotationModifier;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueOpaque;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Writes the Limit Rotation constraints of a film also as the limits that 3.0 had in the bones and in the track {@code constraints}, so that the film can be
 * opened there. It is the other way around of {@link LimitRotationMigration}.
 * <ul>
 *     <li>What the constraints of a form do by themselves goes to its bones. What a replay or an animation state changes of it goes to its track, with as few
 *     keyframes as give the same at every tick.</li>
 *     <li>3.0 has no influence: a limit is there from the half of it on. The order between the limits and the other constraints is lost.</li>
 *     <li>3.0 keeps the constraints, which it does not know, and the marks that are left next to the old limits. With a mark {@link LimitRotationMigration}
 *     knows that they say the same as the constraints, and drops them.</li>
 * </ul>
 */
public final class CompatibleLimits
{
    /** The mark of a form, with the bones whose limits come from constraints. Only an id with a namespace is kept by a form that does not know it. */
    public static final String MARK = "bbs:compatible_limits";

    private static final String TRACK_MARK = "_compatible";
    private static final float HALF = 0.5F;
    /** How far from the curve a track can be, in degrees. */
    private static final float TOLERANCE = 0.05F;
    /** What has no modifiers inside and can be long. */
    private static final Set<String> SKIPPED = Set.of("keyframes", "properties", "modifier_keyframes", "actions", "pov");

    /** The ticks something keyed changes in. */
    private record Span(int first, int last)
    {}

    private CompatibleLimits()
    {}

    /** Whether the data of a film has limits to write. It is only a look, which costs little when there are none. */
    public static boolean isNeeded(MapType film)
    {
        return hasLimits(film.get("replays"));
    }

    private static boolean hasLimits(BaseType data)
    {
        if (data instanceof ListType list)
        {
            for (BaseType element : list)
            {
                if (hasLimits(element))
                {
                    return true;
                }
            }
        }
        else if (data instanceof MapType map)
        {
            for (String key : map.keys())
            {
                BaseType value = map.get(key);

                if (value.isString() ? value.asString().equals(LimitRotationModifier.ID.toString()) : !SKIPPED.contains(key) && hasLimits(value))
                {
                    return true;
                }
            }
        }

        return false;
    }

    /** @param film one that nobody else uses: it is changed, and the frames of its forms too */
    public static void write(Film film)
    {
        int duration = film.camera.calculateDuration();

        for (Replay replay : film.replays.getList())
        {
            Form root = replay.form.get();

            if (root != null)
            {
                writeForm(root);
                writeTracks(root, replay, replay.properties, replay.modifierKeyframes, replay.contextModifiers, duration);
            }
        }
    }

    /** The limits that the forms of a tree have by themselves, and the ones of their animation states. */
    public static void writeForm(Form form)
    {
        if (form instanceof ModelForm model)
        {
            Map<String, BoneConstraint> limits = getLimits(model);

            limits.forEach((bone, limit) -> model.bones.getOrCreate(bone).constraints.set(limit));
            mark(model, limits.keySet());
        }

        for (AnimationState state : form.states.getAllTyped())
        {
            if (form instanceof ModelForm model)
            {
                Map<ModelForm, String> tracks = Map.of(model, LimitRotationMigration.TRACK);

                writeTracks(List.of(form), tracks, null, ModifierKeyframeContext.ANIMATION_STATE, state.properties, state.modifierKeyframes, state.contextModifiers, state.duration.get());
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                writeForm(part.getForm());
            }
        }
    }

    /**
     * What a replay changes of the limits of its form.
     *
     * @param replay   {@code null} when the form is in none
     * @param duration the ticks that what follows a variable is looked at
     */
    public static void writeTracks(Form root, Replay replay, FormProperties properties, ModifierKeyframeMaps maps, ModifierStack context, int duration)
    {
        List<Form> forms = new ArrayList<>();
        Map<ModelForm, String> tracks = new IdentityHashMap<>();

        collect(root, forms);

        for (Form form : forms)
        {
            if (form instanceof ModelForm model)
            {
                String path = FormUtils.getPath(form);

                tracks.put(model, path.isEmpty() ? LimitRotationMigration.TRACK : path + "/" + LimitRotationMigration.TRACK);
            }
        }

        writeTracks(forms, tracks, replay, ModifierKeyframeContext.FILM_REPLAY, properties, maps, context, duration);
    }

    private static void collect(Form form, List<Form> forms)
    {
        forms.add(form);

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                collect(part.getForm(), forms);
            }
        }
    }

    private static void writeTracks(
        List<Form> forms, Map<ModelForm, String> tracks, Replay replay, ModifierKeyframeContext kind,
        FormProperties properties, ModifierKeyframeMaps maps, ModifierStack context, int duration
    )
    {
        Map<ModelForm, Map<String, BoneConstraint>> own = new IdentityHashMap<>();
        Map<ModelForm, List<Map<String, BoneConstraint>>> samples = new IdentityHashMap<>();
        Span span = getSpan(forms, maps, context, duration);

        for (ModelForm model : tracks.keySet())
        {
            own.put(model, getLimits(model));
            samples.put(model, new ArrayList<>());
        }

        for (int tick = span.first(); tick <= span.last(); tick++)
        {
            for (Form form : forms)
            {
                form.modifierPlayback.set(kind, maps, tick, context);
                form.modifierPlayback.setReplay(replay);
            }

            samples.forEach((model, list) -> list.add(getLimits(model)));
        }

        forms.forEach((form) -> form.modifierPlayback.clear());
        tracks.forEach((model, path) -> writeTrack(model, path, properties, own.get(model), samples.get(model), span.first()));
    }

    /** From before the first keyframe of the limits to after the last one, or all the ticks when something without keyframes moves them. */
    private static Span getSpan(List<Form> forms, ModifierKeyframeMaps maps, ModifierStack context, int duration)
    {
        List<Modifier> modifiers = new ArrayList<>(context.getAllTyped());
        boolean whole = false;
        float first = Float.MAX_VALUE;
        float last = -Float.MAX_VALUE;

        forms.forEach((form) -> modifiers.addAll(form.modifiers.getAllTyped()));

        for (Modifier modifier : modifiers)
        {
            whole |= modifier instanceof VariablesModifier;

            if (modifier instanceof LimitRotationModifier)
            {
                String prefix = ModifierKeyframePaths.instancePrefix(modifier.instanceId.get());
                List<String> paths = new ArrayList<>();

                whole |= maps.expressionPaths().stream().anyMatch((path) -> path.startsWith(prefix));
                maps.forEachPath(paths::add);

                for (String path : paths)
                {
                    KeyframeChannel<?> channel = path.startsWith(prefix) ? maps.get(path) : null;

                    if (channel != null && !channel.isEmpty())
                    {
                        first = Math.min(first, channel.get(0).getTick());
                        last = Math.max(last, channel.get(channel.getKeyframes().size() - 1).getTick());
                    }
                }
            }
        }

        if (first > last)
        {
            return new Span(0, whole ? duration : 0);
        }

        /* Some curves do not go through their first and last keyframes, which are what there is before and after them */
        int from = (int) Math.floor(first) - 1;
        int to = (int) Math.ceil(last) + 1;

        return whole ? new Span(Math.min(0, from), Math.max(duration, to)) : new Span(from, to);
    }

    /** What all the limits on each bone do together at the moment its form is armed for. */
    private static Map<String, BoneConstraint> getLimits(ModelForm form)
    {
        Map<String, BoneConstraint> limits = new TreeMap<>();

        for (LimbConstraint constraint : LimbConstraints.of(form, 0F).bones())
        {
            if (constraint.goal() instanceof LimitRotationGoal goal && constraint.influence() >= HALF)
            {
                add(limits.computeIfAbsent(constraint.bone(), (bone) -> new BoneConstraint()), goal);
            }
        }

        return limits;
    }

    /** One limit after another one is a single one: what the second one does to the ends of the first one. */
    private static void add(BoneConstraint limit, LimitRotationGoal goal)
    {
        float[] numbers = getNumbers(limit);
        boolean[] limited = getSwitches(limit);

        for (int i = 0; i < 3; i++)
        {
            if (goal.limited().has(i))
            {
                float min = Math.min(goal.min().get(i), goal.max().get(i));
                float max = Math.max(goal.min().get(i), goal.max().get(i));

                numbers[i] = limited[i] ? MathUtils.clamp(numbers[i], min, max) : min;
                numbers[i + 3] = limited[i] ? MathUtils.clamp(numbers[i + 3], min, max) : max;
                limited[i] = true;
            }
        }

        set(limit, limited, numbers);
    }

    private static boolean[] getSwitches(BoneConstraint limit)
    {
        return new boolean[] {limit.limitX, limit.limitY, limit.limitZ};
    }

    /** The three smallest angles and the three largest ones. */
    private static float[] getNumbers(BoneConstraint limit)
    {
        return new float[] {limit.minX, limit.minY, limit.minZ, limit.maxX, limit.maxY, limit.maxZ};
    }

    private static void set(BoneConstraint limit, boolean[] limited, float[] numbers)
    {
        limit.limitX = limited[0];
        limit.limitY = limited[1];
        limit.limitZ = limited[2];
        limit.minX = numbers[0];
        limit.minY = numbers[1];
        limit.minZ = numbers[2];
        limit.maxX = numbers[3];
        limit.maxY = numbers[4];
        limit.maxZ = numbers[5];
    }

    private static void writeTrack(
        ModelForm form, String path, FormProperties properties, Map<String, BoneConstraint> own, List<Map<String, BoneConstraint>> samples, int first
    )
    {
        Set<String> changed = new TreeSet<>();

        for (Map<String, BoneConstraint> sample : samples)
        {
            Set<String> bones = new HashSet<>(sample.keySet());

            bones.addAll(own.keySet());
            bones.removeIf((bone) -> sample.containsKey(bone) && sample.get(bone).equals(own.get(bone)));
            changed.addAll(bones);
        }

        if (changed.isEmpty())
        {
            return;
        }

        changed.forEach((bone) -> fill(bone, own.get(bone), samples));

        @SuppressWarnings("unchecked")
        KeyframeChannel<BoneConstraints> track = (KeyframeChannel<BoneConstraints>) properties.registerChannel(path, KeyframeFactories.BONE_CONSTRAINTS);

        for (int index : getKeys(samples, changed))
        {
            BoneConstraints value = new BoneConstraints();

            changed.forEach((bone) -> value.controls.put(bone, samples.get(index).get(bone)));
            track.add(new Keyframe<>("", KeyframeFactories.BONE_CONSTRAINTS, first + index, value));
        }

        track.sort();

        MapType mark = new MapType();

        mark.putString("type", MARK);
        properties.add(new ValueOpaque(path + TRACK_MARK, mark));
        mark(form, changed);
    }

    /**
     * Gives a bone something at every tick. An axis that is free keeps the angles it had, so that nothing slides to the ones that it has when it is limited.
     */
    private static void fill(String bone, BoneConstraint own, List<Map<String, BoneConstraint>> samples)
    {
        float[] last = getNumbers(own == null ? new BoneConstraint() : own);

        for (Map<String, BoneConstraint> sample : samples)
        {
            BoneConstraint limit = sample.computeIfAbsent(bone, (key) -> new BoneConstraint());
            boolean[] limited = getSwitches(limit);
            float[] numbers = getNumbers(limit);

            for (int i = 0; i < 6; i++)
            {
                numbers[i] = limited[i % 3] ? numbers[i] : last[i];
            }

            last = numbers;
            set(limit, limited, numbers);

            /* One that says nothing would give the bone its own limits back */
            if (own != null && limit.isDefault())
            {
                limit.minX += 1F;
            }
        }
    }

    /** The ticks that are enough: on the straight line between two of them no angle is farther than {@link #TOLERANCE} from the one it has. */
    private static List<Integer> getKeys(List<Map<String, BoneConstraint>> samples, Set<String> bones)
    {
        List<float[]> numbers = new ArrayList<>();
        List<boolean[]> switches = new ArrayList<>();

        for (Map<String, BoneConstraint> sample : samples)
        {
            float[] all = new float[bones.size() * 6];
            boolean[] limited = new boolean[bones.size() * 3];
            int at = 0;

            for (String bone : bones)
            {
                System.arraycopy(getNumbers(sample.get(bone)), 0, all, at * 6, 6);
                System.arraycopy(getSwitches(sample.get(bone)), 0, limited, at * 3, 3);
                at += 1;
            }

            numbers.add(all);
            switches.add(limited);
        }

        List<Integer> keys = new ArrayList<>();
        float[] low = new float[bones.size() * 6];
        float[] high = new float[bones.size() * 6];
        int from = 0;

        keys.add(0);
        open(low, high);

        for (int i = 1; i < samples.size(); i++)
        {
            /* The switches are the ones of the keyframe before, up to the next one */
            if (i > from + 1 && !(Arrays.equals(switches.get(i - 1), switches.get(from)) && reaches(numbers, from, i, low, high)))
            {
                from = i - 1;
                keys.add(from);
                open(low, high);
            }

            for (int j = 0; j < low.length; j++)
            {
                float change = numbers.get(i)[j] - numbers.get(from)[j];

                low[j] = Math.max(low[j], (change - TOLERANCE) / (i - from));
                high[j] = Math.min(high[j], (change + TOLERANCE) / (i - from));
            }
        }

        int end = samples.size() - 1;
        int last = keys.get(keys.size() - 1);

        if (end > last && !(Arrays.equals(switches.get(end), switches.get(last)) && Arrays.equals(numbers.get(end), numbers.get(last))))
        {
            keys.add(end);
        }

        return keys;
    }

    private static void open(float[] low, float[] high)
    {
        Arrays.fill(low, Float.NEGATIVE_INFINITY);
        Arrays.fill(high, Float.POSITIVE_INFINITY);
    }

    private static boolean reaches(List<float[]> numbers, int from, int to, float[] low, float[] high)
    {
        for (int i = 0; i < low.length; i++)
        {
            float slope = (numbers.get(to)[i] - numbers.get(from)[i]) / (to - from);

            if (slope < low[i] || slope > high[i])
            {
                return false;
            }
        }

        return true;
    }

    private static void mark(Form form, Set<String> bones)
    {
        Set<String> all = new TreeSet<>(bones);
        ListType list = new ListType();

        all.addAll(getMarked(form));
        all.forEach(list::addString);

        if (!all.isEmpty())
        {
            form.add(new ValueOpaque(MARK, list));
        }
    }

    private static Set<String> getMarked(Form form)
    {
        Set<String> bones = new HashSet<>();

        if (form.get(MARK) instanceof ValueOpaque mark && mark.toData() instanceof ListType list)
        {
            list.forEach((bone) -> bones.add(bone.asString()));
        }

        return bones;
    }

    /** Takes out of a form the limits that were written for 3.0. The ones that were given there to other bones stay, to be converted. */
    static void forget(ModelForm form)
    {
        for (String bone : getMarked(form))
        {
            if (form.bones.get(bone) instanceof FormBone found)
            {
                found.constraints.set(new BoneConstraint());
            }
        }

        BaseValue mark = form.get(MARK);

        if (mark != null)
        {
            form.remove(mark);
        }
    }

    /** Takes the mark of a track. @return whether it was written for 3.0, and it says nothing new */
    static boolean forget(FormProperties properties, String path)
    {
        BaseValue mark = properties.get(path + TRACK_MARK);

        if (mark instanceof ValueOpaque)
        {
            properties.remove(mark);

            return true;
        }

        return false;
    }
}
