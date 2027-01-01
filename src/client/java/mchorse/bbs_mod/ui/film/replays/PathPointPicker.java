package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.ui.film.ICursor;
import mchorse.bbs_mod.ui.film.path.PathTimeline;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPathPointKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** Goes from a point of a path to its track. */
public final class PathPointPicker
{
    private PathPointPicker()
    {}

    /**
     * Picks a point as the bones are. A track without keyframes gets its first one, which holds for the whole film: there would be nothing to
     * move otherwise.
     *
     * @param path where the form is in the one of the timeline
     */
    static void pick(UIKeyframeEditor editor, ICursor cursor, PathForm form, String path, String bone, boolean insert)
    {
        String point = PathPointTracks.getAnyPoint(bone);
        UIKeyframeSheet sheet = getSheet(editor, path, point);

        if (sheet == null && point != null)
        {
            PathTimeline timeline = PathTimeline.of(editor.view, form);

            /* A path with many points does not list all their tracks */
            if (timeline == null || !timeline.list(point))
            {
                return;
            }

            editor = timeline.getEditor();
            sheet = getSheet(editor, path, point);
        }

        if (sheet != null)
        {
            UIReplaysEditorUtils.pickProperty(editor, cursor, "", sheet, insert || sheet.channel.isEmpty());

            if (editor.editor instanceof UIPathPointKeyframeFactory factory)
            {
                factory.pickHandle(PathPointTracks.getHandleSide(bone));
            }
        }
    }

    /** Selects the keyframe of a point that is the closest to the cursor, which stays where it is. A point without keyframes gets none. */
    public static void show(UIKeyframeEditor editor, ICursor cursor, String path, String point)
    {
        UIKeyframeSheet sheet = getSheet(editor, path, point);
        Keyframe closest = sheet == null ? null : UIReplaysEditorUtils.getClosestKeyframe(sheet, cursor.getCursor());

        if (closest != null)
        {
            UIReplaysEditorUtils.forceSelectInSheet(editor.view.getGraph(), sheet, closest);
        }
    }

    /** The track of a point, with the groups it is in unfolded, or null when it is not listed. */
    private static UIKeyframeSheet getSheet(UIKeyframeEditor editor, String path, String point)
    {
        UIKeyframeSheet sheet = editor == null || point == null ? null : editor.view.getGraph().getSheet(PathPointTracks.getTrack(path, point));

        if (sheet != null)
        {
            for (UIKeyframeElement element : editor.view.getDopeSheet().getElements())
            {
                if (element instanceof UIKeyframeGroup group)
                {
                    group.unfoldTo(sheet);
                }
            }
        }

        return sheet;
    }
}
