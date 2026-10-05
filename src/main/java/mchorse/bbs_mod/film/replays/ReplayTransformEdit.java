package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.LinkedHashMap;
import java.util.Map;

/** One frame of replay movement, preserving double precision and original keyframe metadata. */
public final class ReplayTransformEdit
{
    private static final String[] CHANNELS = {"x", "y", "z", "pitch", "yaw", "headYaw", "bodyYaw"};

    private final ValueGroup group;
    private final float tick;
    private final Map<String, Double> initial = new LinkedHashMap<>();
    private final Map<String, Double> applied = new LinkedHashMap<>();
    private final Map<String, BaseType> snapshots = new LinkedHashMap<>();

    public ReplayTransformEdit(ValueGroup group, float tick)
    {
        this.group = group;
        this.tick = tick;

        for (String id : CHANNELS)
        {
            KeyframeChannel<Double> channel = this.channel(id);
            double value = channel.interpolate(tick);

            this.initial.put(id, value);
            this.applied.put(id, value);
            this.snapshots.put(id, channel.toData());
        }
    }

    @SuppressWarnings("unchecked")
    private KeyframeChannel<Double> channel(String id)
    {
        return (KeyframeChannel<Double>) this.group.get(id);
    }

    public double initial(String id)
    {
        return this.initial.get(id);
    }

    public void apply(double dx, double dy, double dz, double pitchDelta, double yawDelta)
    {
        Map<String, Double> values = new LinkedHashMap<>();

        values.put("x", this.initial("x") + dx);
        values.put("y", this.initial("y") + dy);
        values.put("z", this.initial("z") + dz);
        values.put("pitch", Math.max(-90D, Math.min(90D, this.initial("pitch") + pitchDelta)));

        for (String id : new String[] {"yaw", "headYaw", "bodyYaw"})
        {
            values.put(id, this.initial(id) + yawDelta);
        }

        if (values.entrySet().stream().allMatch(entry -> Math.abs(entry.getValue() - this.applied.get(entry.getKey())) < 1E-9D))
        {
            return;
        }

        this.group.preNotify();

        for (Map.Entry<String, Double> entry : values.entrySet())
        {
            String id = entry.getKey();
            double value = entry.getValue();

            if (Math.abs(value - this.applied.get(id)) < 1E-9D)
            {
                continue;
            }

            if (Math.abs(value - this.initial(id)) < 1E-9D)
            {
                this.channel(id).fromData(this.snapshots.get(id));
            }
            else
            {
                this.channel(id).insert(this.tick, value);
            }

            this.applied.put(id, value);
        }

        this.group.postNotify();
    }
}
