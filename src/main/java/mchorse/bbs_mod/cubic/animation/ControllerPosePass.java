package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.IModelInstance;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.animation.controller.ControllerContext;
import mchorse.bbs_mod.cubic.animation.controller.ControllerLayerMixer;
import mchorse.bbs_mod.cubic.animation.controller.ControllerPoseEvaluator;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile;
import mchorse.bbs_mod.cubic.animation.controller.ControllerRuntime;
import mchorse.bbs_mod.cubic.animation.controller.ControllerScript;
import mchorse.bbs_mod.cubic.animation.controller.ControllerView;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerControllerQueries;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Adapter pass for Bedrock's additive transform layers. Keeps the normal BBS pose as its base. */
public final class ControllerPosePass
{
    public final ControllerRuntime runtime;
    private final ControllerProfile profile;
    private final PlayerControllerQueries queries;
    private final ControllerView view;
    private final Map<String, RigBone> bones = new LinkedHashMap<>();
    private final Map<String, Transform> initial = new LinkedHashMap<>();
    private final Map<String, Transform> output = new LinkedHashMap<>();
    private IModel model;
    private IModelInstance instance;
    private Map<String, float[]> tickPose = Map.of();
    private final ControllerPoseEvaluator evaluator = new ControllerPoseEvaluator();

    public ControllerPosePass(ControllerProfile profile)
    {
        this(profile, ControllerView.WORLD);
    }

    public ControllerPosePass(ControllerProfile profile, ControllerView view)
    {
        this.profile = profile;
        this.runtime = new ControllerRuntime(profile);
        this.queries = new PlayerControllerQueries(profile.settings, view);
        this.view = view;
        this.runtime.context.queries(this.queries);
    }

    public void owner(ControllerContext owner, String slot)
    {
        this.queries.attached(slot);
        this.runtime.context.set("c.owning_entity", owner);
        this.runtime.context.set("c.item_slot", slot);
        this.runtime.context.set("c.is_first_person", this.view == ControllerView.FIRST_PERSON ? 1D : 0D);
    }

    public void tick(IEntity entity, IModel model)
    {
        if (entity == null) return;
        this.queries.bind(entity, model, 0F);
        if (this.instance != null && this.runtime.ticks() > 0L)
        {
            try (Scope scope = this.scope(entity, model, 1F))
            {
                this.tickPose = this.evaluate(this.instance, entity, 1F);
            }
        }
        this.queries.bind(entity, model, 0F);
        this.queries.pose(this.tickPose);
        this.queries.tick(this.runtime.context);
        this.queries.holdItems(this.profile.heldItems, this.runtime.context);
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
        this.instance = instance;
        IModel model = instance.getModel();
        if (entity == null && this.runtime.ticks() == 0L) return;
        if (this.runtime.ticks() == 0L) this.tick(entity, model);
        this.bind(model);
        for (Map.Entry<String, RigBone> entry : this.bones.entrySet()) this.output.get(entry.getKey()).copy(entry.getValue().getBoneTransform());
        this.queries.bind(entity, model, partial);
        try (Scope scope = this.scope(entity, model, partial))
        {
            Map<String, float[]> pose = this.evaluate(instance, entity, partial);
            for (Map.Entry<String, float[]> entry : pose.entrySet())
            {
                Transform output = this.output.get(entry.getKey());
                if (output == null) continue;
                float[] channels = entry.getValue();
                output.translate.add(channels[0], channels[1], channels[2]);
                float radians = this.bones.get(entry.getKey()).isRotationInDegrees() ? 1F : (float) (Math.PI / 180D);
                output.rotate.add(-channels[3] * radians, -channels[4] * radians, channels[5] * radians);
                output.scale.mul(channels[6], channels[7], channels[8]);
            }
        }
        finally
        {
            this.queries.pose(this.tickPose);
            for (Map.Entry<String, RigBone> entry : this.bones.entrySet()) entry.getValue().getBoneTransform().copy(this.output.get(entry.getKey()));
        }
    }

    /** The bones of the profile that are seen from the eyes at this moment. */
    public Set<String> firstPersonBones(IEntity entity, IModel model, float partial)
    {
        Set<String> bones = new LinkedHashSet<>();

        try (Scope scope = this.scope(entity, model, partial))
        {
            for (Map.Entry<String, ControllerScript> entry : this.profile.firstPerson.entrySet())
            {
                if (ControllerContext.truth(entry.getValue().evaluate(this.runtime.context)))
                {
                    bones.add(entry.getKey());
                }
            }
        }

        return bones;
    }

    private Map<String, float[]> evaluate(IModelInstance instance, IEntity entity, float partial)
    {
        List<ControllerRuntime.Sample> layers = this.runtime.layers(partial);
        Map<String, float[]> pose = this.evaluator.evaluate(layers, partial,
            (sample, accumulated) -> this.sample(instance, entity, partial, sample, accumulated));
        Map<String, Float> relative = new LinkedHashMap<>();
        for (ControllerRuntime.Sample sample : layers)
        {
            Animation animation = instance.getAnimations().get(sample.animation());
            if (animation == null) continue;
            float weight = sample.weight();
            for (ControllerRuntime.Fade fade : sample.fades())
            {
                float factor = fade.factor(partial);
                weight *= fade.incoming() ? factor : 1F - factor;
            }
            if (weight <= 0F) continue;
            for (Map.Entry<String, AnimationPart> part : animation.parts.entrySet())
            {
                if (part.getValue().entityRotation) relative.merge(part.getKey(), weight, Float::sum);
            }
        }
        /* Parent rotations can change in later layers. Resolve the reference frame
         * once, after the complete additive pose and all fade branches are known. */
        ControllerBoneTransforms.resolveEntityRotations(this.bones, pose, relative);
        return pose;
    }

    private Map<String, float[]> sample(IModelInstance instance, IEntity entity, float partial,
        ControllerRuntime.Sample sample, Map<String, float[]> accumulated)
    {
        Map<String, float[]> pose = new LinkedHashMap<>();
        Animation animation = instance.getAnimations().get(sample.animation());
        if (animation == null || sample.weight() == 0F) return pose;
        this.runtime.context.animationTime = sample.time();
        this.runtime.context.stateTime = sample.stateTime();
        this.queries.pose(accumulated);
        for (Map.Entry<String, AnimationPart> part : animation.parts.entrySet())
        {
            String name = part.getKey();
            if (!this.bones.containsKey(name)) continue;
            float[] previous = accumulated.getOrDefault(name, ControllerLayerMixer.identity());
            float[] channels = ControllerPoseEvaluator.sample(part.getValue(), (float) (sample.time() * 20D), this.runtime.context, previous);
            for (int i = 0; i < channels.length; i++)
            {
                channels[i] = i < 6 ? channels[i] * sample.weight() : 1F + (channels[i] - 1F) * sample.weight();
            }
            pose.put(name, channels);
        }
        return pose;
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
