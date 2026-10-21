package mchorse.bbs_mod.modifiers;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.outline.OutlineModifier;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Converts the outline properties that model forms used to have (and the tracks that keyed them in films and animation
 * states) into an Outline modifier, when the data is loaded. It is the reference for turning a property into a modifier:
 * <ol>
 *     <li>the form reader hands it the raw data of the form; what it finds is kept in {@link Form#legacy} and, when the
 *     outline was on, an Outline modifier is added to the form (with a fixed instance id, so loading the same data twice
 *     never adds a second one);</li>
 *     <li>the holders of keyed tracks (a replay, an animation state) hand it their tracks, and each one moves to the keyed
 *     parameter of the modifier of the form it belonged to (creating that modifier, disabled, when only the tracks existed);</li>
 *     <li>nothing is written back: the old keys and tracks are gone from memory, so the next save drops them.</li>
 * </ol>
 */
public final class OutlineMigration
{
    /** The instance id of the modifier a form gets from its old properties. */
    public static final String LEGACY_ID = "legacy_outline";

    public static final String ENABLED = "outline";
    public static final String COLOR = "outline_color";
    public static final String THICKNESS = "outline_thickness";
    public static final String RAINBOW = "outline_rainbow";
    public static final String RAINBOW_SPEED = "outline_rainbow_speed";
    public static final String RAINBOW_SCALE = "outline_rainbow_scale";

    public static final List<String> KEYS = List.of(ENABLED, COLOR, THICKNESS, RAINBOW, RAINBOW_SPEED, RAINBOW_SCALE);

    private static final Logger LOGGER = LogUtils.getLogger();

    private OutlineMigration()
    {}

    /** @return whether a property id (the last segment of a track path) is one of the old outline properties */
    public static boolean isLegacyKey(String leaf)
    {
        return KEYS.contains(leaf);
    }

    /** @return the path of the form a track belonged to, relative to the root ({@code "2/0/"} for the first part of the third part), from the full track path */
    public static String prefixOf(String path)
    {
        int slash = path.lastIndexOf('/');

        return slash < 0 ? "" : path.substring(0, slash + 1);
    }

    public static String leafOf(String path)
    {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** @return the body part indices of a prefix, or {@code null} when it is not a chain of numbers */
    public static List<Integer> indicesOf(String prefix)
    {
        List<Integer> indices = new ArrayList<>();

        if (prefix.isEmpty())
        {
            return indices;
        }

        for (String segment : prefix.split("/"))
        {
            try
            {
                indices.add(Integer.parseInt(segment));
            }
            catch (NumberFormatException e)
            {
                return null;
            }
        }

        return indices;
    }

    /**
     * The modifier the old static values of a form stand for.
     *
     * @param legacy  the old keys found in the data of the form (missing ones are the old defaults)
     * @param enabled whether the outline was on
     */
    public static OutlineModifier fromLegacy(MapType legacy, boolean enabled)
    {
        OutlineModifier modifier = new OutlineModifier();

        modifier.instanceId.set(LEGACY_ID);
        modifier.enabled.set(enabled);

        if (legacy.has(COLOR))
        {
            ValueColor color = new ValueColor("color", Color.white());

            color.fromData(legacy.get(COLOR));
            modifier.setColor(color.get().getARGBColor());
        }

        modifier.thickness.set(legacy.getFloat(THICKNESS, modifier.thickness.get()));
        modifier.rainbow.set(legacy.getBool(RAINBOW, false));
        modifier.rainbowSpeed.set(legacy.getFloat(RAINBOW_SPEED, modifier.rainbowSpeed.get()));
        modifier.rainbowScale.set(legacy.getFloat(RAINBOW_SCALE, modifier.rainbowScale.get()));

        return modifier;
    }

    /**
     * Moves one old track to the keyed parameters of the modifier. The boolean of the old toggle becomes the keyed
     * {@code enabled}; the color becomes its four channels.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void copyTrack(KeyframeChannel<?> track, String leaf, OutlineModifier modifier, ModifierKeyframeMaps maps)
    {
        String id = modifier.instanceId.get();

        switch (leaf)
        {
            case ENABLED -> copy(track, maps, id, "enabled", KeyframeFactories.BOOLEAN, (v) -> v);
            case THICKNESS -> copy(track, maps, id, "thickness", KeyframeFactories.FLOAT, (v) -> v);
            case RAINBOW -> copy(track, maps, id, "rainbow", KeyframeFactories.BOOLEAN, (v) -> v);
            case RAINBOW_SPEED -> copy(track, maps, id, "rainbow_speed", KeyframeFactories.FLOAT, (v) -> v);
            case RAINBOW_SCALE -> copy(track, maps, id, "rainbow_scale", KeyframeFactories.FLOAT, (v) -> v);
            case COLOR ->
            {
                copy(track, maps, id, "color_r", KeyframeFactories.FLOAT, (v) -> ((Color) v).r);
                copy(track, maps, id, "color_g", KeyframeFactories.FLOAT, (v) -> ((Color) v).g);
                copy(track, maps, id, "color_b", KeyframeFactories.FLOAT, (v) -> ((Color) v).b);
                copy(track, maps, id, "color_a", KeyframeFactories.FLOAT, (v) -> ((Color) v).a);
            }
            default ->
            {}
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void copy(KeyframeChannel<?> track, ModifierKeyframeMaps maps, String id, String param, IKeyframeFactory factory, Function<Object, Object> convert)
    {
        KeyframeChannel target = maps.getOrCreate(ModifierKeyframePaths.path(id, maps.getActiveBank(id), param), factory);

        if (target == null)
        {
            return;
        }

        for (Object object : track.getKeyframes())
        {
            Keyframe source = (Keyframe) object;
            Keyframe keyframe = new Keyframe(source.getId(), factory, source.getTick(), convert.apply(source.getValue()));

            keyframe.getInterpolation().copy(source.getInterpolation());
            keyframe.curves.copy(source.curves);
            target.add(keyframe);
        }
    }

    /**
     * The form reader calls this with the raw data of every form it loads. Only model forms had the properties.
     */
    public static void migrateForm(Form form, MapType data)
    {
        if (!(form instanceof ModelForm) || data == null)
        {
            return;
        }

        boolean found = false;

        for (String key : KEYS)
        {
            if (data.has(key))
            {
                form.legacy.put(key, data.get(key).copy());
                found = true;
            }
        }

        if (found && data.getBool(ENABLED, false))
        {
            legacyModifier(form, true);
        }

        /* An animation state keys the properties of the form that owns it */
        for (AnimationState state : form.states.getAllTyped())
        {
            migrateTracks(form, state.properties, state.modifierKeyframes);
        }
    }

    /**
     * Moves the old outline tracks of a holder (a replay, an animation state) onto the modifiers of the forms they
     * belonged to. The path of a track is the chain of body part indices from {@code root} and the property id.
     */
    public static void migrateTracks(Form root, FormProperties properties, ModifierKeyframeMaps maps)
    {
        if (root == null || properties == null || maps == null)
        {
            return;
        }

        Map<String, KeyframeChannel<?>> legacy = new LinkedHashMap<>();

        for (Map.Entry<String, KeyframeChannel> entry : properties.properties.entrySet())
        {
            if (isLegacyKey(leafOf(entry.getKey())))
            {
                legacy.put(entry.getKey(), entry.getValue());
            }
        }

        if (legacy.isEmpty())
        {
            return;
        }

        Set<String> claimed = new HashSet<>();
        Map<Form, OutlineModifier> modifiers = new IdentityHashMap<>();

        for (Map.Entry<String, KeyframeChannel<?>> entry : legacy.entrySet())
        {
            String path = entry.getKey();
            Form form = resolve(root, prefixOf(path));

            if (form instanceof ModelForm)
            {
                OutlineModifier modifier = modifiers.computeIfAbsent(form, (f) ->
                {
                    OutlineModifier found = legacyModifier(f, false);

                    /* Two forms of one holder cannot share an instance id: their keys would mix */
                    if (!claimed.add(found.instanceId.get()))
                    {
                        found.regenerateInstanceId();
                        claimed.add(found.instanceId.get());
                    }

                    return found;
                });

                copyTrack(entry.getValue(), leafOf(path), modifier, maps);
            }
            else
            {
                LOGGER.warn("Outline track {} dropped: the form it belonged to is not a model form", path);
            }

            properties.properties.remove(path);
            properties.remove(entry.getValue());
        }
    }

    /** @return the form at the end of a chain of body part indices, or {@code null} */
    private static Form resolve(Form root, String prefix)
    {
        List<Integer> indices = indicesOf(prefix);

        if (indices == null)
        {
            return null;
        }

        Form current = root;

        for (int index : indices)
        {
            List<BodyPart> parts = current.parts.getAllTyped();

            if (index < 0 || index >= parts.size() || parts.get(index).getForm() == null)
            {
                return null;
            }

            current = parts.get(index).getForm();
        }

        return current;
    }

    /** The modifier a form got from its old properties, or a new one (added to the stack) built from what was kept of them. */
    private static OutlineModifier legacyModifier(Form form, boolean enabled)
    {
        for (Modifier modifier : form.modifiers.getAllTyped())
        {
            if (modifier instanceof OutlineModifier outline && LEGACY_ID.equals(outline.instanceId.get()))
            {
                return outline;
            }
        }

        OutlineModifier modifier = fromLegacy(form.legacy, enabled);

        form.modifiers.addModifier(modifier);

        return modifier;
    }
}
