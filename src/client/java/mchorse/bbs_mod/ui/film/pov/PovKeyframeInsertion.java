package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.api.adapter.hud.HotbarReplayCapture;
import mchorse.bbs_mod.film.pov.PovCapture;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor.ReplayCategory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.ArrayList;
import java.util.List;

/** Section-aware insertion uses the same replay undo scope and never falls through to movement recording. */
public final class PovKeyframeInsertion
{
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void bodyParts(Replay replay, float tick)
    {
        List<UIKeyframeSheet> sheets = new ArrayList<>();
        PovTimelineSheets.add(replay, sheets, ReplayCategory.POV_BODY_PARTS);
        BaseValue.edit(replay.pov.hand.bodyPartTracks, group ->
        {
            for (UIKeyframeSheet sheet : sheets)
            {
                KeyframeChannel channel = sheet.channel;
                Object value = channel.isEmpty() && sheet.property != null ? sheet.property.get() : channel.interpolate(tick);
                PerLimbService.PoseBonePath bone = PerLimbService.parsePoseBonePath(channel.getId());
                if (value instanceof Pose pose && bone != null)
                {
                    value = pose.transforms.getOrDefault(bone.bone(), new PoseTransform());
                }
                if (value != null)
                {
                    channel.insert(tick, channel.getFactory().copy(value));
                }
            }
        });
    }

    public static void insert(Replay replay, ReplayCategory section, int tick)
    {
        if (section == ReplayCategory.POV_BODY_PARTS)
        {
            bodyParts(replay, tick);
            return;
        }
        PovCapture capture = new PovCapture(replay);
        capture.capture(tick);
        BaseValue.edit(replay, value ->
        {
            switch (section)
            {
                case POV_HAND -> PovRecording.merge(replay.pov.hand, capture.data.hand, tick, tick);
                case POV_HUD ->
                {
                    PovRecording.merge(replay.pov.hud, capture.data.hud, tick, tick);
                    if (replay.keyframes.get(HotbarReplayCapture.TRACK) instanceof KeyframeChannel<?> snapshot)
                    {
                        PovRecording.mergeChannel(snapshot, capture.hud, tick, tick);
                    }
                }
                case POV_ACTIONS ->
                {
                    PovRecording.merge(replay.pov.camera, capture.data.camera, tick, tick);
                    PovRecording.merge(replay.pov.overlays, capture.data.overlays, tick, tick);
                    capture.mergeVisuals(replay);
                }
                default -> capture.merge(replay);
            }
        });
    }

    private PovKeyframeInsertion()
    {}
}
