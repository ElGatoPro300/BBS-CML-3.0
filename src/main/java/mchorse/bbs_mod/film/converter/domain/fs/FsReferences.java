package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.HashMap;
import java.util.Map;

/**
 * Turns what a BBS FS film addresses by id (a replay, a body part) into the list positions 3.0 uses. It reads the film as it
 * was before the conversion, so the ids are still there. Films of the first FS versions address by position: those are accepted too.
 */
public final class FsReferences
{
    /** What a reference that points at nothing becomes. */
    public static final int NONE = -1;

    private final ListType replays;
    private final int[] positions;
    private final Map<String, Integer> ids = new HashMap<>();

    /** @return whether the text is an id of BBS FS: eight hexadecimal digits with at least one letter */
    public static boolean isId(String text)
    {
        return text != null && text.matches("[0-9a-f]{8}") && !text.matches("[0-9]+");
    }

    /** The body parts of the data of a form, whichever of its two shapes it has. */
    public static ListType parts(MapType form)
    {
        if (form == null)
        {
            return new ListType();
        }

        MapType nested = form.getMap("bodyParts");

        return nested.has("parts") ? nested.getList("parts") : form.getList("parts");
    }

    /**
     * The path of positions of a path of body part ids.
     *
     * @return the path, or {@code null} when it goes through a part that is not there
     */
    public static String formPath(MapType root, String path)
    {
        return resolve(root, path, false);
    }

    /**
     * The same for a path that ends in the name of a bone.
     *
     * @return the path, or {@code null} when it goes through a part that is not there
     */
    public static String bonePath(MapType root, String path)
    {
        return resolve(root, path, true);
    }

    /** The form at the end of a path of ids, or {@code null}. */
    public static MapType form(MapType root, String path)
    {
        MapType form = root;

        if (path.isEmpty())
        {
            return form;
        }

        for (String segment : path.split("/"))
        {
            ListType parts = parts(form);
            int index = position(parts, segment);

            if (index < 0 || !(parts.getMap(index).get("form") instanceof MapType child))
            {
                return null;
            }

            form = child;
        }

        return form;
    }

    private static String resolve(MapType root, String path, boolean bone)
    {
        if (path.isEmpty())
        {
            return "";
        }

        String[] segments = path.split("/");
        StringBuilder result = new StringBuilder();
        MapType form = root;
        int i = 0;

        for (; i < segments.length; i++)
        {
            ListType parts = parts(form);
            int index = position(parts, segments[i]);

            if (index < 0)
            {
                break;
            }

            result.append(result.isEmpty() ? "" : "/").append(index);
            form = parts.getMap(index).getMap("form");
        }

        if (i < segments.length && (!bone || isId(segments[i])))
        {
            return null;
        }

        for (; i < segments.length; i++)
        {
            result.append(result.isEmpty() ? "" : "/").append(segments[i]);
        }

        return result.toString();
    }

    private static int position(ListType list, String address)
    {
        for (int i = 0; i < list.size(); i++)
        {
            if (list.get(i) instanceof MapType map && isId(address) && address.equals(map.getString("id")))
            {
                return i;
            }
        }

        int index = number(address);

        return index < list.size() && index >= 0 && list.get(index) instanceof MapType ? index : NONE;
    }

    private static int number(String text)
    {
        return text.matches("[0-9]{1,7}") ? Integer.parseInt(text) : NONE;
    }

    /**
     * @param replays   the replays of the film before the conversion
     * @param positions where each of them ends up in the converted film
     */
    public FsReferences(ListType replays, int[] positions)
    {
        this.replays = replays;
        this.positions = positions;

        for (int i = 0; i < replays.size(); i++)
        {
            if (replays.get(i) instanceof MapType replay && isId(replay.getString("id")))
            {
                this.ids.putIfAbsent(replay.getString("id"), i);
            }
        }
    }

    /** @return the position the referenced replay ends up at, or {@link #NONE} */
    public int replay(BaseType reference)
    {
        int index = this.index(reference);

        return index < 0 ? NONE : this.positions[index];
    }

    /**
     * The path of a bone of the referenced replay.
     *
     * @return the path, or {@code null} when the replay or a body part of the path is not there
     */
    public String attachment(BaseType reference, String path)
    {
        int index = this.index(reference);

        return index < 0 ? null : bonePath(this.replays.getMap(index).getMap("form"), path);
    }

    /** @return whether the reference says "no replay", which is not the same as naming one that is gone */
    public boolean isEmpty(BaseType reference)
    {
        return reference == null || (reference.isNumeric() ? reference.asNumeric().intValue() < 0 : !reference.isString() || reference.asString().isEmpty());
    }

    private int index(BaseType reference)
    {
        if (this.isEmpty(reference))
        {
            return NONE;
        }

        int index = reference.isNumeric()
            ? reference.asNumeric().intValue()
            : this.ids.getOrDefault(reference.asString(), number(reference.asString()));

        return index < this.replays.size() && index >= 0 && this.replays.get(index) instanceof MapType ? index : NONE;
    }
}
