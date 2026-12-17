package mchorse.bbs_mod.utils.keyframes;

import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.function.Consumer;

/** A detached frame that enters its channel only after its value changes. */
public final class PendingKeyframe<T>
{
    private final KeyframeChannel<T> channel;
    private final Keyframe<T> frame;
    private T baseline;
    private boolean committed;

    @SuppressWarnings("unchecked")
    public PendingKeyframe(KeyframeChannel<T> channel, float tick, T value)
    {
        this.channel = channel;
        this.frame = new Keyframe<>("", channel.getFactory(), tick, channel.getFactory().copy(value));
        this.frame.setParent(channel);
        this.frame.setDetached(true);

        Keyframe<T> source = PerLimbService.findExtraSource(channel, tick);

        if (source != null)
        {
            this.frame.copyOverExtra(source);
        }

        this.resetBaseline();
    }

    public Keyframe<T> frame()
    {
        return this.frame;
    }

    public boolean committed()
    {
        return this.committed;
    }

    public void resetBaseline()
    {
        this.baseline = this.channel.getFactory().copy(this.frame.getValue());
    }

    private void snapRoundoff(Object value, Object baseline)
    {
        if (value instanceof Pose pose && baseline instanceof Pose original)
        {
            for (String bone : pose.transforms.keySet())
            {
                this.snapRoundoff(pose.transforms.get(bone), original.transforms.get(bone));
            }
        }
        else if (value instanceof Transform transform && baseline instanceof Transform original)
        {
            snapVector(transform.translate, original.translate);
            snapVector(transform.rotate, original.rotate);
            snapVector(transform.scale, original.scale);
            snapVector(transform.pivot, original.pivot);
        }
    }

    private static void snapVector(Vector3f value, Vector3f baseline)
    {
        if (Math.abs(value.x - baseline.x) < 1E-5F)
        {
            value.x = baseline.x;
        }
        if (Math.abs(value.y - baseline.y) < 1E-5F)
        {
            value.y = baseline.y;
        }
        if (Math.abs(value.z - baseline.z) < 1E-5F)
        {
            value.z = baseline.z;
        }
    }

    public void edit(Consumer<T> mutation)
    {
        if (this.committed)
        {
            this.channel.preNotify();
        }

        mutation.accept(this.frame.getValue());
        this.snapRoundoff(this.frame.getValue(), this.baseline);
        boolean changed = !this.channel.getFactory().compare(this.baseline, this.frame.getValue());

        if (changed && !this.committed)
        {
            this.channel.preNotify();
            this.frame.setDetached(false);
            this.channel.add(this.frame);
            this.channel.sort();
            this.committed = true;
            this.channel.postNotify();
        }
        else if (this.committed)
        {
            if (!changed)
            {
                this.channel.remove(this.channel.getKeyframes().indexOf(this.frame));
                this.frame.setDetached(true);
                this.committed = false;
            }

            this.channel.postNotify();
        }
    }
}
