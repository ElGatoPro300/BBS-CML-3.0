package mchorse.bbs_mod.film.capture.nbt;

/**
 * The id of the track of an NBT key in a replay: {@code mob_nbt/} and the flat path of the key. A key
 * that is a byte, a short or a complex value ends with a mark, because the same keyframes (integer, string)
 * hold the other kinds too and the id is all a saved track has to say which NBT type to write back.
 */
public final class NbtTrackId
{
    public static final String PREFIX = "mob_nbt/";
    /** The prefix of the tracks of the data tracker of a mob: the name of the entry follows it. */
    public static final String DATA_PREFIX = "mob_data/";

    private static final String BYTE_MARK = "@b";
    private static final String SHORT_MARK = "@s";
    private static final String COMPLEX_MARK = "@c";

    private NbtTrackId()
    {}

    /** The id of the track of a flat key: the kind of the value is inside each keyframe, so the id has no mark. */
    public static String of(String flatKey)
    {
        return PREFIX + flatKey;
    }

    /** The id that the first tracks used: a mark for the kinds that their keyframes could not say. Only to read what they wrote. */
    public static String of(String flatKey, NbtValueKind kind)
    {
        return PREFIX + flatKey + markOf(kind);
    }

    /** The id of the track of an entry of the data tracker. */
    public static String ofData(String name)
    {
        return DATA_PREFIX + name;
    }

    public static boolean isDataTrack(String id)
    {
        return id != null && id.startsWith(DATA_PREFIX) && id.length() > DATA_PREFIX.length();
    }

    /** The name of the entry of the id of a data track, or {@code null} when the id is not one. */
    public static String dataName(String id)
    {
        return isDataTrack(id) ? id.substring(DATA_PREFIX.length()) : null;
    }

    /** Whether the id is the track of an NBT key or of an entry of the data tracker: none of them is a property of the form. */
    public static boolean isAnyTrack(String id)
    {
        return isTrack(id) || isDataTrack(id);
    }

    public static boolean isTrack(String id)
    {
        return id != null && id.startsWith(PREFIX) && id.length() > PREFIX.length();
    }

    /** The flat key of the id of a track, or {@code null} when the id is not one. */
    public static String flatKey(String id)
    {
        if (!isTrack(id))
        {
            return null;
        }

        String path = id.substring(PREFIX.length());

        return markedKind(id) == null ? path : path.substring(0, path.length() - 2);
    }

    /** The kind a mark says (byte, short or complex), or {@code null} when the id has none and the keyframes decide. */
    public static NbtValueKind markedKind(String id)
    {
        if (!isTrack(id))
        {
            return null;
        }

        if (id.endsWith(BYTE_MARK))
        {
            return NbtValueKind.BYTE;
        }
        else if (id.endsWith(SHORT_MARK))
        {
            return NbtValueKind.SHORT;
        }
        else if (id.endsWith(COMPLEX_MARK))
        {
            return NbtValueKind.COMPLEX;
        }

        return null;
    }

    private static String markOf(NbtValueKind kind)
    {
        switch (kind)
        {
            case BYTE:
                return BYTE_MARK;
            case SHORT:
                return SHORT_MARK;
            case COMPLEX:
                return COMPLEX_MARK;
            default:
                return "";
        }
    }
}
