package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsKeyframeBaker;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * The modifiers of 3.0 that stand for what a form of BBS FS keeps in itself. The tracks of a replay and of the animation states can
 * ask for one the form does not have yet, so they are gathered here and put in the forms at the end.
 *
 * <p>The id of a modifier comes from the place of its form in the replay: the tracks of a form and of its body parts share a map.
 */
public final class FsModifiers
{
    private final Map<String, Map<String, MapType>> forms = new LinkedHashMap<>();
    private final String prefix;

    public FsModifiers()
    {
        this("fs");
    }

    /** @param prefix what the ids of the modifiers start with */
    public FsModifiers(String prefix)
    {
        this.prefix = prefix;
    }

    /**
     * @param form  the place of the form in the replay, by the positions of the body parts
     * @param name  what tells the modifier from the other ones of its form
     */
    public MapType get(String form, String type, String name)
    {
        return this.forms.computeIfAbsent(form, (key) -> new LinkedHashMap<>()).computeIfAbsent(type + "_" + name, (key) ->
        {
            MapType modifier = new MapType();

            modifier.putString("type", "bbs:" + type);
            modifier.putString("instance_id", this.prefix + "_" + form.replace('/', '_') + "_" + key);

            return modifier;
        });
    }

    /**
     * Adds the track of one parameter of a modifier, from the keyframes of another track.
     *
     * @param keyed the tracks of the modifiers of the replay or the state
     * @param value the value of the parameter from the one of the keyframe
     * @return false when the parameter already had a track, which stays
     */
    public static boolean key(MapType keyed, MapType modifier, String parameter, MapType channel, Function<BaseType, BaseType> value, MigrationContext context)
    {
        return key(keyed, ModifierKeyframePaths.path(modifier.getString("instance_id"), parameter), channel, value, context);
    }

    /** The same for a track whose path is already known. */
    public static boolean key(MapType keyed, String path, MapType channel, Function<BaseType, BaseType> value, MigrationContext context)
    {
        if (keyed.has(path))
        {
            return false;
        }

        MapType copy = channel.copy().asMap();

        copy.putString("type", "float");

        for (BaseType entry : copy.getList("keyframes"))
        {
            if (entry instanceof MapType key)
            {
                key.put("value", value.apply(key.get("value")));
            }
        }

        FsKeyframeBaker.bake(copy, context);
        keyed.put(path, copy);

        return true;
    }

    /** Puts the modifiers in the form and in its body parts. */
    public void write(MapType form)
    {
        this.write(form, "");
    }

    private void write(MapType form, String path)
    {
        Map<String, MapType> modifiers = this.forms.get(path);

        if (modifiers != null)
        {
            ListType stack = new ListType();

            modifiers.values().forEach(stack::add);
            form.put("modifiers", stack);
        }

        ListType parts = FsReferences.parts(form);

        for (int i = 0; i < parts.size(); i++)
        {
            if (parts.get(i) instanceof MapType part && part.get("form") instanceof MapType child)
            {
                this.write(child, child(path, i));
            }
        }
    }

    /** The place of a form that hangs from another one. */
    public static String child(String form, int part)
    {
        return join(form, String.valueOf(part));
    }

    public static String join(String form, String child)
    {
        return form.isEmpty() || child.isEmpty() ? form + child : form + "/" + child;
    }
}
