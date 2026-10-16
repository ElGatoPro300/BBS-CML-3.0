package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIPoseTrackTree;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.HashSet;
import java.util.Set;

/** Uses the existing visibility settings and localized controls for bone tracks. */
public final class PoseTrackMenus
{
    private PoseTrackMenus()
    {}

    public static void add(ContextMenuManager menu, UIKeyframeDopeSheet graph, UIKeyframeSheet sheet, Runnable refresh)
    {
        if (graph.poseTree.tracks().isEmpty())
        {
            return;
        }
        if (sheet != null && sheet.isBoneTrack)
        {
            menu.action(Icons.INVISIBLE, UIKeys.DOCK_HIDE, () ->
            {
                Set<String> disabled = new HashSet<>(BBSSettings.disabledSheets.get());
                for (UIKeyframeSheet child : graph.poseTree.branch(sheet))
                {
                    disabled.add(child.id);
                }
                BBSSettings.disabledSheets.set(disabled);
                refresh.run();
            });
        }
        menu.action(Icons.VISIBLE, UIKeys.DOCK_SHOW, () ->
        {
            Set<String> disabled = new HashSet<>(BBSSettings.disabledSheets.get());
            disabled.removeIf(PerLimbService::isPoseBoneChannel);
            disabled.remove(UIPoseTrackTree.ANIMATED_ONLY);
            BBSSettings.disabledSheets.set(disabled);
            refresh.run();
        });
        boolean animated = BBSSettings.disabledSheets.get().contains(UIPoseTrackTree.ANIMATED_ONLY);
        menu.action(animated ? Icons.CHECKMARK : Icons.FILTER, UIKeys.FILM_REPLAY_ANIMATION_TO_POSE_ONLY_KEYFRAMES, () ->
        {
            Set<String> disabled = new HashSet<>(BBSSettings.disabledSheets.get());
            if (!disabled.remove(UIPoseTrackTree.ANIMATED_ONLY))
            {
                disabled.add(UIPoseTrackTree.ANIMATED_ONLY);
            }
            BBSSettings.disabledSheets.set(disabled);
            refresh.run();
        });
    }
}
