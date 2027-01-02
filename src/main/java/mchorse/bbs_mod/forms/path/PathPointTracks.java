package mchorse.bbs_mod.forms.path;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.utils.StringUtils;

/** The names a point of a path has: the one of its track, as {@code points/p1/point}, and the one it has as a bone, as {@code point_p1}. */
public final class PathPointTracks
{
    public static final String POINTS = "points";
    public static final String CHANNEL = "point";

    private static final String BONE = "point_";
    private static final String BEFORE = "handle_in_";
    private static final String AFTER = "handle_out_";

    private PathPointTracks()
    {}

    public static String getBone(String point)
    {
        return BONE + point;
    }

    /** The id of the point that has that name as a bone, or null. */
    public static String getPoint(String bone)
    {
        return bone.startsWith(BONE) && bone.length() > BONE.length() ? bone.substring(BONE.length()) : null;
    }

    /** The name of a handle of a point, as {@code handle_in_p1}. Only the ones of the point that is edited are there. */
    public static String getHandleBone(String point, PathHandles.Side side)
    {
        return (side == PathHandles.Side.BEFORE ? BEFORE : AFTER) + point;
    }

    /** Which handle has that name as a bone, or null. */
    public static PathHandles.Side getHandleSide(String bone)
    {
        return bone.startsWith(BEFORE) ? PathHandles.Side.BEFORE : bone.startsWith(AFTER) ? PathHandles.Side.AFTER : null;
    }

    /** The id of the point whose handle has that name as a bone, or null. */
    public static String getHandlePoint(String bone)
    {
        PathHandles.Side side = getHandleSide(bone);

        return side == null ? null : bone.substring((side == PathHandles.Side.BEFORE ? BEFORE : AFTER).length());
    }

    /** @param form where the path is in the form of the replay */
    public static String getTrack(String form, String point)
    {
        return StringUtils.combinePaths(form, POINTS + FormUtils.PATH_SEPARATOR + point + FormUtils.PATH_SEPARATOR + CHANNEL);
    }

    /** The path of the bone of the point that a track moves, or null when it is not the track of a point. */
    public static String getTrackBone(String track)
    {
        String[] segments = track.split(FormUtils.PATH_SEPARATOR);
        int last = segments.length - 1;

        if (last < 2 || !segments[last].equals(CHANNEL) || !segments[last - 2].equals(POINTS))
        {
            return null;
        }

        String form = track.substring(0, track.length() - (POINTS.length() + segments[last - 1].length() + CHANNEL.length() + 2));

        return form + getBone(segments[last - 1]);
    }

    /** The point whose handles or itself has that name as a bone, or null. */
    public static String getAnyPoint(String bone)
    {
        String point = getPoint(bone);

        return point == null ? getHandlePoint(bone) : point;
    }
}
