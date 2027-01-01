package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.pov.PovHandPlayback;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import net.minecraft.world.InteractionHand;

import java.util.List;

/** Maps a native item editor document onto the replay's source-local hand tracks. */
public final class PovHeldItemEditor
{
    public static PovHeldItemPalette open(UIElement parent, UIFilmPanel panel, Replay replay,
        List<Replay> selected, InteractionHand hand, Runnable updated)
    {
        int cursor = panel.getCursor();
        int tick = replay.getTick(cursor);
        PovPlaybackFrame frame = new PovPlaybackFrame(panel.getData(), replay, null, tick, null);
        ItemForm item = sample(frame, hand);
        ItemForm other = sample(frame, hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        Form reference = replay.pov.hand.baseForm.get();
        reference = FormUtils.copy(reference == null ? replay.form.get() : reference);
        boolean left = replay.pov.hand.leftMainArm.interpolate(tick, false) == (hand == InteractionHand.MAIN_HAND);
        return PovHeldItemPalette.open(parent, item, new PovHeldItemPreviewScene(reference, other, left), edited ->
        {
            BaseValue.edit(panel.getData().replays, IValueListener.FLAG_UNMERGEABLE, value ->
            {
                for (Replay target : selected) commit(target, target.getTick(cursor), hand, edited);
            });
            updated.run();
        });
    }

    private static ItemForm sample(PovPlaybackFrame frame, InteractionHand hand)
    {
        ItemForm item = new ItemForm();
        item.stack.set(PovHandPlayback.sampleItem(frame, hand).copy());
        Pose pose = frame.replay().pov.hand.itemPose.interpolate(frame.tick());
        PoseTransform transform = pose == null ? null : pose.transforms.get(hand == InteractionHand.MAIN_HAND ? "main" : "off");
        if (transform != null) item.transform.get().copy(transform);
        return item;
    }

    private static void commit(Replay replay, int tick, InteractionHand hand, ItemForm item)
    {
        Pose current = replay.pov.hand.itemPose.interpolate(tick);
        Pose pose = current == null ? new Pose() : current.copy();
        PoseTransform transform = pose.transforms.computeIfAbsent(hand == InteractionHand.MAIN_HAND ? "main" : "off", key -> new PoseTransform());
        transform.copy(item.transform.get());
        replay.pov.hand.itemPose.insert(tick, pose);
        (hand == InteractionHand.MAIN_HAND ? replay.pov.hand.mainItem : replay.pov.hand.offItem)
            .insert(tick, HotbarClientItems.encode(item.stack.get()));
    }

    private PovHeldItemEditor()
    {}
}
