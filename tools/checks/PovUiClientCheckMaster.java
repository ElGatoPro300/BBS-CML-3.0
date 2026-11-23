import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.film.ClipTimelineActions;
import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.ui.film.replays.ReplayChannelSheetBuilder;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor.ReplayCategory;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.PendingKeyframe;

import java.lang.reflect.Field;

/** Regression checks for All, native clip locks and pending POV key extras after master integration. */
public final class PovUiClientCheckMaster
{
    public static void verify(UIClips timeline, PovToastClip toast) throws Exception
    {
        Replay replay = new Replay("master-all");
        replay.form.set(new ModelForm());
        require(ReplayChannelSheetBuilder.build(replay, ReplayCategory.ALL).sheets.stream()
            .noneMatch(sheet -> sheet.channel == replay.pov.hand.mainItem), "All created POV sheets for an empty replay");
        replay.pov.enabled.set(true);
        require(ReplayChannelSheetBuilder.build(replay, ReplayCategory.ALL).sheets.stream()
            .noneMatch(sheet -> sheet.channel == replay.pov.hand.mainItem), "Channels included native POV hand sheets");
        require(ReplayChannelSheetBuilder.build(replay, ReplayCategory.POV).sheets.stream()
            .anyMatch(sheet -> sheet.channel == replay.pov.hand.mainItem), "The POV aggregate omitted native hand sheets");
        require(ReplayChannelSheetBuilder.build(replay, ReplayCategory.POV_HAND).sheets.stream()
            .noneMatch(sheet -> sheet.channel == replay.pov.hud.cursorX), "Master mixed HUD and hand categories");
        replay.pov.hand.color.insert(0F, Color.white());
        Keyframe<Color> source = replay.pov.hand.color.get(0);
        source.getInterpolation().setInterp(Interpolations.CONST);
        source.setNoshadingOpacity(true);
        PendingKeyframe<Color> pending = new PendingKeyframe<>(replay.pov.hand.color, 5F, Color.white());
        require(pending.frame().getInterpolation().getInterp() == Interpolations.CONST && pending.frame().isNoshadingOpacity(),
            "Pending POV color keys lost interpolation or no-shading metadata");
        pending.edit(color -> color.r = 0.25F);
        require(pending.committed() && replay.pov.hand.color.getKeyframes().size() == 2, "Pending POV edit did not commit normally");
        Field field = UIClips.class.getDeclaredField("actions");
        field.setAccessible(true);
        ClipTimelineActions actions = (ClipTimelineActions) field.get(timeline);
        timeline.setSelected(toast);
        toast.tick.set(5);
        actions.toggleLocked();
        PovToastClip copy = new PovToastClip();
        copy.fromData(toast.toData());
        require(toast.locked.get() && copy.locked.get(), "POV clip lock did not persist");
        actions.shiftToCursor();
        actions.removeSelected();
        require(toast.tick.get() == 5 && timeline.getClipsFromSelection().contains(toast), "Native timeline changed a locked POV clip");
        actions.toggleLocked();
        actions.removeSelected();
        require(timeline.getClipsFromSelection().isEmpty(), "Native timeline could not remove an unlocked POV clip");
        System.out.println("PASS: master All/POV categories, pending color interpolation/no-shading and native POV clip lock/unlock protection");
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
