package mchorse.bbs_mod.camera.clips.effects;

import mchorse.bbs_mod.camera.clips.ActorPose;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.clips.misc.TrackerFrame;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;

import org.joml.Vector3d;

import java.util.Map;

public class EffectsClientClip extends EffectsClip
{
    public EffectsClientClip()
    {}

    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        super.applyClip(context, position);

        /* The focus is found where the actors are drawn, not where they were for a clip that follows them late */
        if (context instanceof CameraClipContext camera && !camera.isPast())
        {
            this.applyFocusTarget(camera);
        }
    }

    private void applyFocusTarget(CameraClipContext context)
    {
        Map<String, Double> values = getValues(context);
        KeyframeChannel<?> strength = (KeyframeChannel<?>) this.activeValues().get(FOCUS_STRENGTH);

        if (values == null || strength == null || strength.isEmpty() || !this.isGroupEnabled("focus"))
        {
            return;
        }

        ActorPose actor = context.getActor(this.focusActor.get());

        if (actor == null)
        {
            return;
        }

        IEntity entity = actor.entity();
        double x = entity.getX();
        double y = entity.getY();
        double z = entity.getZ();
        TrackerFrame frame = TrackerFrame.resolve(context.entities, actor, TrackerFrame::collectBones, this.focusBone.get(), x, y, z);

        if (frame == null)
        {
            return;
        }

        Vector3d point = frame.position(new Point(0D, 0D, 0D));

        values.put(FOCUS_TARGET_X, point.x);
        values.put(FOCUS_TARGET_Y, point.y);
        values.put(FOCUS_TARGET_Z, point.z);
    }

    @Override
    protected void breakDownClip(Clip original, int offset)
    {
        super.breakDownClip(original, offset);

        for (KeyframeChannel<?> channel : this.channels.getAllKeyframeChannels())
        {
            breakDownTrimAfterSplit(channel, offset);
        }

        EffectsClip effectsClip = (EffectsClip) original;

        for (KeyframeChannel<?> channel : effectsClip.channels.getAllKeyframeChannels())
        {
            breakDownTrimOriginalTail(channel, offset);
        }
    }

    /** Shift keyframes after splitting: drop everything before tick 0 on the new clip. */
    private static void breakDownTrimAfterSplit(KeyframeChannel<?> channel, int offset)
    {
        channel.moveX(-offset);

        KeyframeSegment<?> segment = channel.find(0);

        if (segment != null)
        {
            while (segment.a != channel.get(0))
            {
                channel.remove(0);
            }
        }
    }

    /** On the source clip, drop keyframes after the split point. */
    private static void breakDownTrimOriginalTail(KeyframeChannel<?> channel, int offset)
    {
        KeyframeSegment<?> segment = channel.find(offset);

        if (segment == null)
        {
            return;
        }

        while (segment.b != channel.get(channel.getKeyframes().size() - 1))
        {
            channel.remove(channel.getKeyframes().size() - 1);
        }
    }

    @Override
    protected Clip create()
    {
        return new EffectsClientClip();
    }
}
