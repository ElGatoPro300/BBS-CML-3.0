package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.forms.path.ValuePathPoint;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;

import java.util.Map;

/** Describes the tracks of the points of a path, which the track layout folds into one "Points" group. */
public final class PathPointSheets
{
    public static final String GROUP_SUFFIX = ":points";

    /** With more tracks than this, the group starts folded. */
    private static final int MANY = 16;

    private PathPointSheets()
    {}

    /** @return the name of the track of a point, by its place in the path now, or null when the property is not a point */
    public static IKey title(BaseValue property)
    {
        ValuePathPoints points = getPoints(property);

        return points == null ? null : UIKeys.FORMS_PATH_POINT_NUMBER.format(points.indexOf(property.getParent().getId()) + 1);
    }

    /** The points of the path that a group is of, or null when it is not one of those groups. */
    public static ValuePathPoints getPoints(UIKeyframeGroup group)
    {
        return group instanceof UIKeyframeTrackLayout.TrackGroup track && track.id.endsWith(GROUP_SUFFIX) && !group.children.isEmpty()
            && group.children.get(0) instanceof UIKeyframeSheet sheet ? getPoints(sheet.property) : null;
    }

    /** Folds the group of a path that has many tracks, if nobody has said how it has to be. */
    static void fold(UIKeyframeTrackLayout.TrackGroup group, Map<String, Boolean> collapsed)
    {
        if (group.id.endsWith(GROUP_SUFFIX) && !collapsed.containsKey(group.id))
        {
            group.collapsed = group.children.size() > MANY;
        }
    }

    public static boolean isPoint(UIKeyframeSheet sheet)
    {
        return !sheet.isBoneTrack && getPoints(sheet.property) != null;
    }

    private static ValuePathPoints getPoints(BaseValue property)
    {
        return property != null && property.getParent() instanceof ValuePathPoint point && point.getParent() instanceof ValuePathPoints points ? points : null;
    }
}
