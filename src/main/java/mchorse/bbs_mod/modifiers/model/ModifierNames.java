package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

/**
 * The names a modifier is given by the user, one per language: the name of a modifier is written in the language that is on when it is edited, and
 * it is shown when that language is on; the other languages keep their own, and where there is none the modifier shows the name of its type. Kept in
 * {@link Modifier#names} as a map of language to name. Zero-UI.
 */
public final class ModifierNames
{
    private ModifierNames()
    {
    }

    /** @return the name the modifier has in a language, or an empty string when it has none */
    public static String get(Modifier modifier, String language)
    {
        if (modifier == null || language == null)
        {
            return "";
        }

        MapType names = read(modifier);

        return names.has(language, BaseType.TYPE_STRING) ? names.getString(language) : "";
    }

    /**
     * Sets the name of the modifier in a language; an empty name takes it away (the modifier shows the name of its type again there).
     *
     * @return whether the stored names changed
     */
    public static boolean set(Modifier modifier, String language, String name)
    {
        if (modifier == null || language == null || language.isEmpty())
        {
            return false;
        }

        String clean = name == null ? "" : name.trim();
        MapType names = read(modifier);

        if (clean.equals(names.has(language, BaseType.TYPE_STRING) ? names.getString(language) : ""))
        {
            return false;
        }

        if (clean.isEmpty())
        {
            names.remove(language);
        }
        else
        {
            names.putString(language, clean);
        }

        modifier.names.set(names.isEmpty() ? "" : DataToString.toString(names));

        return true;
    }

    private static MapType read(Modifier modifier)
    {
        String stored = modifier.names.get();

        if (stored == null || stored.isEmpty())
        {
            return new MapType();
        }

        MapType names = DataToString.mapFromString(stored);

        return names == null ? new MapType() : names;
    }
}
