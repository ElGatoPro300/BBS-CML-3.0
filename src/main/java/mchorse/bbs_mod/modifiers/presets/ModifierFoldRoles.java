package mchorse.bbs_mod.modifiers.presets;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a layout preset keeps of the folded tracks of the modifiers timeline (see modifier-presets-blueprint.md, MP7): not the keys of
 * one film (they carry the id of a modifier) but the **role** of what is folded, so it holds in any film: the id of a modifier type, with
 * a suffix for one of its subgroups ({@code bbs:shake/masks}), or a folder by its name ({@code folder/Colour}). Zero-UI.
 *
 * <p>A role is only a default: the fold a user makes on one track after it is stored on that track and wins (D-8).</p>
 */
public final class ModifierFoldRoles
{
    private static final String FOLDER_ROLE = "folder/";

    private ModifierFoldRoles()
    {}

    /** The role of the fold of a modifier row, or of its subgroup when there is a suffix. */
    public static String role(String typeId, String suffix)
    {
        return suffix == null || suffix.isEmpty() ? typeId : typeId + "/" + suffix;
    }

    /**
     * Whether a track is folded: the fold the user made on it, else the role its subgroup (the key is the instance id and a suffix) was
     * given by a layout preset, else the default of the code.
     */
    public static boolean folded(ValueEditorLayout layout, String foldKey, String instanceId, String typeId, boolean defaultFolded)
    {
        boolean subgroup = foldKey != null && foldKey.length() > instanceId.length() + 1 && foldKey.startsWith(instanceId + "/");

        return layout.isModifierTrackFolded(foldKey, role(typeId, subgroup ? foldKey.substring(instanceId.length() + 1) : ""), defaultFolded);
    }

    /** The role of a folder of the film side of the timeline. */
    public static String folderRole(String name)
    {
        return FOLDER_ROLE + name;
    }

    /**
     * The role of a fold key, or {@code null} when it has none (a nested region, a folder of a body part, an instance that is not in the
     * film).
     *
     * @param typeOf the type id of each instance of the film
     */
    public static String roleOfKey(String key, Map<String, String> typeOf)
    {
        if (key == null || key.isEmpty() || key.startsWith("region/"))
        {
            return null;
        }

        if (key.startsWith("folder/"))
        {
            /* folder/<prefix>/<name>: only the folders of the film, whose prefix is empty */
            String rest = key.substring("folder/".length());

            return rest.startsWith("/") && rest.length() > 1 ? folderRole(rest.substring(1)) : null;
        }

        int slash = key.indexOf('/');
        String id = slash < 0 ? key : key.substring(0, slash);
        String type = typeOf.get(id);

        return type == null ? null : role(type, slash < 0 ? "" : key.substring(slash + 1));
    }

    /**
     * The folded roles to save: what the layout already had as roles, with what the user has folded or opened on the instances of the
     * film on top. When two instances of a type disagree the folded one wins.
     */
    public static Map<String, Boolean> capture(ValueEditorLayout layout, Map<String, String> typeOf)
    {
        Map<String, Boolean> roles = new LinkedHashMap<>(layout.getFoldRoles());
        Map<String, Boolean> seen = new HashMap<>();

        for (Map.Entry<String, Boolean> entry : layout.getModifierTrackFolds().entrySet())
        {
            String role = roleOfKey(entry.getKey(), typeOf);

            if (role != null)
            {
                seen.merge(role, entry.getValue(), (a, b) -> a || b);
            }
        }

        roles.putAll(seen);

        return roles;
    }

    /**
     * Makes the roles of a preset the defaults of the layout, and forgets the folds made by hand on the instances those roles reach, so
     * the preset wins now and what is folded after wins over it.
     */
    public static void apply(ValueEditorLayout layout, Map<String, String> typeOf, Map<String, Boolean> modifierRoles, Map<String, Boolean> groupRoles)
    {
        List<String> reached = new ArrayList<>();

        for (String key : layout.getModifierTrackFolds().keySet())
        {
            String role = roleOfKey(key, typeOf);

            if (role != null && modifierRoles.containsKey(role))
            {
                reached.add(key);
            }
        }

        layout.setFoldRoles(modifierRoles, groupRoles);
        layout.removeModifierTrackFolds(reached);
    }

    /** The type id of every modifier of a film by its instance id: the replays (the stacks of their context and of their forms) and the clip modifiers. */
    public static Map<String, String> typesOf(Film film)
    {
        Map<String, String> types = new HashMap<>();

        if (film == null)
        {
            return types;
        }

        collect(film.clipModifiers, types);

        for (Replay replay : film.replays.getAllTyped())
        {
            collect(replay.contextModifiers, types);
            collect(replay.form.get(), types);
        }

        return types;
    }

    private static void collect(Form form, Map<String, String> types)
    {
        if (form == null)
        {
            return;
        }

        collect(form.modifiers, types);

        for (BodyPart part : form.parts.getAllTyped())
        {
            collect(part.getForm(), types);
        }
    }

    private static void collect(ModifierStack stack, Map<String, String> types)
    {
        for (Modifier modifier : stack.getAllTyped())
        {
            types.put(modifier.instanceId.get(), modifier.getType().toString());
        }
    }
}
