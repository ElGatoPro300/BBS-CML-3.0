package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.utils.pose.Transform.RotationMode;

import java.util.LinkedHashMap;
import java.util.Map;

/** Samples each source against the same base pose, so disjoint masks cannot steal weight. */
public final class AnimationPoseMixer
{
    private IModel model;
    private final Map<String, RigBone> bones = new LinkedHashMap<>();
    private final Map<String, Transform> base = new LinkedHashMap<>();
    private final Map<String, Transform> mixed = new LinkedHashMap<>();

    public void apply(IEntity entity, IModel model, Map<ActionPlayback, Float> weights, float partialTick, boolean overlay)
    {
        if (model == null || weights.isEmpty()) return;
        this.bind(model);
        if (this.bones.isEmpty())
        {
            this.applySequential(entity, model, weights, partialTick, overlay);
            return;
        }
        for (Map.Entry<String, RigBone> entry : this.bones.entrySet())
        {
            this.base.get(entry.getKey()).copy(entry.getValue().getBoneTransform());
            this.mixed.get(entry.getKey()).copy(entry.getValue().getBoneTransform());
        }
        float total = 0F;
        for (float weight : weights.values()) total += weight;
        float cumulative = Math.max(0F, 1F - total);
        for (Map.Entry<ActionPlayback, Float> entry : weights.entrySet())
        {
            this.restore(this.base);
            entry.getKey().apply(entity, model, partialTick, 1F, overlay);
            cumulative += entry.getValue();
            float factor = entry.getValue() / cumulative;
            for (Map.Entry<String, RigBone> bone : this.bones.entrySet())
            {
                Transform result = this.mixed.get(bone.getKey());
                Transform sample = bone.getValue().getBoneTransform();
                this.interpolate(result, sample, factor, bone.getValue().isRotationInDegrees());
            }
        }
        this.restore(this.mixed);
    }

    private void interpolate(Transform result, Transform sample, float factor, boolean degrees)
    {
        if (result.rotationMode != RotationMode.EULER || sample.rotationMode != RotationMode.EULER)
        {
            result.lerp(sample, factor);
            return;
        }
        float x = result.rotate.x;
        float y = result.rotate.y;
        float z = result.rotate.z;
        result.lerp(sample, factor);
        float period = degrees ? 360F : (float) (Math.PI * 2D);
        result.rotate.set(this.angle(x, sample.rotate.x, factor, period),
            this.angle(y, sample.rotate.y, factor, period), this.angle(z, sample.rotate.z, factor, period));
    }

    private float angle(float from, float to, float factor, float period)
    {
        float delta = (to - from) % period;
        if (delta > period / 2F) delta -= period;
        if (delta < -period / 2F) delta += period;
        return from + delta * factor;
    }

    private void bind(IModel model)
    {
        if (this.model == model) return;
        this.model = model;
        this.bones.clear();
        this.base.clear();
        this.mixed.clear();
        for (String name : model.getAllGroupKeys())
        {
            RigBone bone = model.getBone(name);
            if (bone != null)
            {
                this.bones.put(name, bone);
                this.base.put(name, new Transform());
                this.mixed.put(name, new Transform());
            }
        }
    }

    private void restore(Map<String, Transform> pose)
    {
        for (Map.Entry<String, RigBone> entry : this.bones.entrySet())
        {
            entry.getValue().getBoneTransform().copy(pose.get(entry.getKey()));
        }
    }

    private void applySequential(IEntity entity, IModel model, Map<ActionPlayback, Float> weights, float partialTick, boolean overlay)
    {
        float total = 0F;
        for (float weight : weights.values()) total += weight;
        float cumulative = overlay ? Math.max(0F, 1F - total) : 0F;
        for (Map.Entry<ActionPlayback, Float> entry : weights.entrySet())
        {
            cumulative += entry.getValue();
            if (cumulative > 0F)
            {
                entry.getKey().apply(entity, model, partialTick, entry.getValue() / cumulative, overlay);
            }
        }
    }
}
