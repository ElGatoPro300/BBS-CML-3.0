package mchorse.bbs_mod.film.capture.nbt;

/**
 * The id of the track of an NBT key in a replay: {@code mob_nbt/} and the flat path of the key. A key
 * that is a byte, a short or a complex value ends with a mark, because the same keyframes (integer, string)
 * hold the other kinds too and the id is all a saved track has to say which NBT type to write back.
 */
public final class NbtTrackId
{
    public static final String PREFIX = "mob_nbt/";

    private static final String BYTE_MARK = "@b";
    private static final String SHORT_MARK = "@s";
    private static final String COMPLEX_MARK = "@c";

    private NbtTrackId()
    {}

    /** The id of the track of a flat key that holds values of the kind. */
    public static String of(String flatKey, NbtValueKind kind)
    {
        return PREFIX + flatKey + markOf(kind);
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
