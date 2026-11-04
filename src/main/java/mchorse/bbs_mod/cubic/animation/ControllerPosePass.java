package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.cubic.CubicModelAnimator;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.IModelInstance;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.animation.controller.ControllerContext;
import mchorse.bbs_mod.cubic.animation.controller.ControllerLayerMixer;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile;
import mchorse.bbs_mod.cubic.animation.controller.ControllerRuntime;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerControllerQueries;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Adapter pass for Bedrock's additive transform layers. Keeps the normal BBS pose as its base. */
public final class ControllerPosePass
{
    public final ControllerRuntime runtime;
    private final ControllerProfile profile;
    private final PlayerControllerQueries queries;
    private final Map<String, RigBone> bones = new LinkedHashMap<>();
    private final Map<String, Transform> initial = new LinkedHashMap<>();
    private final Map<String, Transform> output = new LinkedHashMap<>();
    private IModel model;
    private final ControllerLayerMixer mixer = new ControllerLayerMixer();
    private final Transform sampled = new Transform();

    public ControllerPosePass(ControllerProfile profile)
    {
        this.profile = profile;
        this.runtime = new ControllerRuntime(profile);
        this.queries = new PlayerControllerQueries(profile.settings);
        this.runtime.context.queries(this.queries);
    }

    public void tick(IEntity entity, IModel model)
    {
        if (entity == null) return;
        this.queries.bind(entity, model, 0F);
        this.queries.tick(this.runtime.context);
        this.runtime.tick();
    }

    public boolean handles(ActionPlayback action)
    {
        return action != null && this.profile.nativeEvents.contains(action.action.id);
    }

    /** Explicit editor/form overrides retain the standard BBS action pipeline. */
    public boolean usesDefaults(String role, ActionPlayback action)
    {
        ActionConfig defaults = this.profile.roleDefaults.actions.get(role);
        return action == null || !this.profile.directRoles.contains(role) && (defaults == null || defaults.equals(action.config));
    }

    public Scope scope(IEntity entity, IModel model, float partial)
    {
        if (entity != null && this.runtime.ticks() == 0L) this.tick(entity, model);
        this.queries.bind(entity, model, partial);
        ControllerContext previous = this.profile.parser.bind(this.runtime.context);
        return new Scope(previous, this.runtime.context.render(partial));
    }

    public final class Scope implements AutoCloseable
    {
        private final ControllerContext previous;
        private final ControllerContext.Scope render;

        private Scope(ControllerContext previous, ControllerContext.Scope render)
        {
            this.previous = previous;
            this.render = render;
        }

        @Override
        public void close()
        {
            this.render.close();
            ControllerPosePass.this.profile.parser.bind(this.previous);
        }
    }

    public void apply(IEntity entity, IModelInstance instance, float partial)
    {
        IModel model = instance.getModel();
        if (entity == null && this.runtime.ticks() == 0L) return;
        if (this.runtime.ticks() == 0L) this.tick(entity, model);
        this.bind(model);
        for (Map.Entry<String, RigBone> entry : this.bones.entrySet()) this.output.get(entry.getKey()).copy(entry.getValue().getBoneTransform());
        this.queries.bind(entity, model, partial);
        try (Scope scope = this.scope(entity, model, partial))
        {
            List<ControllerLayerMixer.Layer> layers = new ArrayList<>();
            for (ControllerRuntime.Sample sample : this.runtime.layers(partial))
            {
                Animation animation = instance.getAnimations().get(sample.animation());
                if (animation == null || sample.weight() == 0F) continue;
                boolean direct = model instanceof Model && animation.parser == this.profile.parser;
                if (!direct) model.resetPose();
                this.runtime.context.animationTime = sample.time();
                this.runtime.context.stateTime = sample.stateTime();
                if (!direct) model.apply(entity, animation, (float) (sample.time() * 20D), 1F, partial, true);
                Map<String, float[]> pose = new LinkedHashMap<>();
                for (Map.Entry<String, AnimationPart> part : animation.parts.entrySet())
                {
                    String name = part.getKey();
                    RigBone bone = this.bones.get(name);
                    if (bone == null) continue;
                    Transform initial = this.initial.get(name);
                    Transform value = bone.getBoneTransform();
                    if (direct)
                    {
                        CubicModelAnimator.sample(part.getValue(), (float) (sample.time() * 20D), this.sampled);
                        this.sampled.translate.add(initial.translate);
                        this.sampled.rotate.add(initial.rotate);
                        this.sampled.scale.mul(initial.scale);
                        value = this.sampled;
                    }
                    float weight = sample.weight();
                    float[] channels = ControllerLayerMixer.identity();
                    channels[0] = (value.translate.x - initial.translate.x) * weight;
                    channels[1] = (value.translate.y - initial.translate.y) * weight;
                    channels[2] = (value.translate.z - initial.translate.z) * weight;
                    float degrees = bone.isRotationInDegrees() ? 1F : (float) (180D / Math.PI);
                    channels[3] = (value.rotate.x - initial.rotate.x) * weight * degrees;
                    channels[4] = (value.rotate.y - initial.rotate.y) * weight * degrees;
                    channels[5] = (value.rotate.z - initial.rotate.z) * weight * degrees;
                    channels[6] = this.scale(value.scale.x, initial.scale.x, weight);
                    channels[7] = this.scale(value.scale.y, initial.scale.y, weight);
                    channels[8] = this.scale(value.scale.z, initial.scale.z, weight);
                    pose.put(name, channels);
                }
                layers.add(new ControllerLayerMixer.Layer(pose, sample.fades()));
            }
            for (Map.Entry<String, float[]> entry : this.mixer.mix(layers, partial).entrySet())
            {
                Transform output = this.output.get(entry.getKey());
                float[] channels = entry.getValue();
                output.translate.add(channels[0], channels[1], channels[2]);
                float radians = this.bones.get(entry.getKey()).isRotationInDegrees() ? 1F : (float) (Math.PI / 180D);
                output.rotate.add(channels[3] * radians, channels[4] * radians, channels[5] * radians);
                output.scale.mul(channels[6], channels[7], channels[8]);
            }
        }
        finally
        {
            for (Map.Entry<String, RigBone> entry : this.bones.entrySet()) entry.getValue().getBoneTransform().copy(this.output.get(entry.getKey()));
        }
    }

    private float scale(float value, float initial, float weight)
    {
        return initial == 0F ? 1F : 1F + (value / initial - 1F) * weight;
    }

    private void bind(IModel model)
    {
        if (this.model == model) return;
        this.model = model;
        Map<String, Transform> saved = new LinkedHashMap<>();
        for (String name : model.getAllGroupKeys())
        {
            RigBone bone = model.getBone(name);
            if (bone == null) continue;
            this.bones.put(name, bone);
            saved.put(name, new Transform());
            saved.get(name).copy(bone.getBoneTransform());
            this.initial.put(name, new Transform());
            this.output.put(name, new Transform());
        }
        model.resetPose();
        for (String name : this.bones.keySet())
        {
            this.initial.get(name).copy(this.bones.get(name).getBoneTransform());
            this.bones.get(name).getBoneTransform().copy(saved.get(name));
        }
    }
}
