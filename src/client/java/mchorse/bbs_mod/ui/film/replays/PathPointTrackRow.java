package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.forms.path.ValuePathPoint;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.PathPointSheets;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroupPager;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;

import java.util.List;

/** Gives the groups of the points of the paths that have many the control that goes through the ones without keyframes, which are not listed. */
final class PathPointTrackRow
{
    private PathPointTrackRow()
    {}

    static void add(List<UIKeyframeElement> elements, UIReplaysEditor editor)
    {
        for (UIKeyframeElement element : elements)
        {
            if (!(element instanceof UIKeyframeGroup group))
            {
                continue;
            }

            ValuePathPoints points = PathPointSheets.getPoints(group);

            if (points == null)
            {
                add(group.children, editor);
            }
            else if (points.isPaged())
            {
                group.pager = new UIKeyframeGroupPager(
                    () -> getIndex(points), () -> points.getList().size(), (index) -> list(editor, group, points, index), () -> ask(editor, group, points),
                    UIKeys.FORMS_PATH_PAGER);
            }
        }
    }

    private static int getIndex(ValuePathPoints points)
    {
        return points.indexOf(points.getListed().getId());
    }

    /** Lists the track of the point at that place, held inside the points there are. */
    private static void list(UIReplaysEditor editor, UIKeyframeGroup group, ValuePathPoints points, int index)
    {
        List<ValuePathPoint> list = points.getList();

        group.collapsed = false;
        points.setListed(list.get(Math.max(0, Math.min(list.size() - 1, index))).getId());
        editor.updateChannelsList();
    }

    private static void ask(UIReplaysEditor editor, UIKeyframeGroup group, ValuePathPoints points)
    {
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(UIKeys.FORMS_PATH_JUMP, UIKeys.FORMS_PATH_PAGER_TIP, (text) ->
        {
            try
            {
                list(editor, group, points, Integer.parseInt(text.trim()) - 1);
            }
            catch (NumberFormatException exception)
            {
                /* Not a number: the point that is listed stays */
            }
        });

        panel.text.setText(String.valueOf(getIndex(points) + 1));
        UIOverlay.addOverlay(editor.getContext(), panel, 300, 0.25F);
    }
}
