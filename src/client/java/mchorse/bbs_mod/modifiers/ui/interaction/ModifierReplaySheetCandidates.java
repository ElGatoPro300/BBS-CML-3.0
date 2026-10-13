package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.ui.film.replays.ReplayChannelSheetBuilder;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Overlayable replay sheets for the film Replay binding picker.
 * Uses {@code tabsEnabled=false} so one pass covers player / actions / model / pose.
 */
public final class ModifierReplaySheetCandidates
{
    private ModifierReplaySheetCandidates()
    {
    }

    /**
     * Stable id → sheet map (insertion order) for list chrome + accept handlers.
     */
    public static Map<String, UIKeyframeSheet> collectById(Replay replay)
    {
        Map<String, UIKeyframeSheet> byId = new LinkedHashMap<>();

        if (replay == null)
        {
            return byId;
        }

        ReplayChannelSheetBuilder.Result built = ReplayChannelSheetBuilder.build(
            replay,
            UIReplaysEditor.ReplayCategory.PLAYER,
            false
        );

        addEligible(byId, built.sheets);

        for (List<UIKeyframeSheet> tabs : built.poseTabs.values())
        {
            addEligible(byId, tabs);
        }

        return byId;
    }

    public static List<String> ids(Replay replay)
    {
        return new ArrayList<>(collectById(replay).keySet());
    }

    private static void addEligible(Map<String, UIKeyframeSheet> byId, List<UIKeyframeSheet> sheets)
    {
        if (sheets == null)
        {
            return;
        }

        for (UIKeyframeSheet sheet : sheets)
        {
            if (!ModifierReplayBindingFromSheet.isEligible(sheet))
            {
                continue;
            }

            String id = sheet.id;

            if (id == null || id.isEmpty() || byId.containsKey(id))
            {
                continue;
            }

            byId.put(id, sheet);
        }
    }
}
