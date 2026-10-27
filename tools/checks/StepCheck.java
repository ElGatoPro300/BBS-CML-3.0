import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.modifiers.glint.GlintModifier;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.OverrideOp;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.step.StepClock;
import mchorse.bbs_mod.modifiers.step.StepGroups;
import mchorse.bbs_mod.modifiers.step.StepModifier;
import mchorse.bbs_mod.modifiers.step.StepModifierType;
import mchorse.bbs_mod.modifiers.step.StepSettings;
import mchorse.bbs_mod.modifiers.step.StepTimeline;
import mchorse.bbs_mod.modifiers.trail.TimedHistory;

import java.util.List;
import java.util.Set;

/** Checks the data of the Step Interpolation modifier: the grid of time, the settings, the type and a round trip. */
public class StepCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    public static void main(String[] args)
    {
        /* The grid */
        check(StepClock.stepped(0F, 2F, 0F) == 0F && StepClock.stepped(1F, 2F, 0F) == 0F && StepClock.stepped(2F, 2F, 0F) == 2F, "a step of 2 holds ticks 0 and 1 and jumps at 2");
        check(StepClock.stepped(3.9F, 2F, 0F) == 2F && StepClock.stepped(4F, 2F, 0F) == 4F, "a fractional tick falls in the step it is in (the edge belongs to the next one)");
        check(StepClock.stepped(5F, 3F, 1F) == 4F && StepClock.stepped(4F, 3F, 1F) == 4F && StepClock.stepped(3.5F, 3F, 1F) == 1F, "the offset shifts the grid (steps of 3 starting at 1)");
        check(StepClock.stepped(-0.5F, 2F, 0F) == -2F && StepClock.stepped(-2F, 2F, 0F) == -2F, "negative ticks step downwards");
        check(StepClock.stepped(2.7F, 1F, 0F) == 2F, "a step of 1 removes the fraction of the tick");
        check(Math.abs(StepClock.stepped(7.54F, 0.5F, 0F) - 7.5F) < 1.0E-5F && Math.abs(StepClock.stepped(2.5F, 1.5F, 0F) - 1.5F) < 1.0E-5F, "a step can have decimals (1.5, 0.5)");
        check(Math.abs(StepClock.stepped(7.54F, 0.01F, 0F) - 7.5F) < 1.0E-5F && Math.abs(StepClock.stepped(7.54F, -4F, 0F) - 7.5F) < 1.0E-5F, "a step below the minimum (0.1) counts as the minimum");
        check(StepClock.stepped(2500F, 5000F, 0F) == 2000F, "a step above the maximum counts as the maximum");
        check(StepClock.stepped(Float.NaN, 2F, 0F) != StepClock.stepped(Float.NaN, 2F, 0F) && StepClock.stepped(Float.POSITIVE_INFINITY, 2F, 0F) == Float.POSITIVE_INFINITY, "a tick that is not a number is returned as it is");
        check(StepClock.stepped(5F, Float.NaN, 0F) == 4F && StepClock.stepped(5F, 2F, Float.NaN) == 4F, "a step or an offset that is not a number falls back to the default");

        float previous = StepClock.stepped(-10F, 3F, 0.5F);
        boolean monotonic = true;
        boolean idempotent = true;

        for (float t = -10F; t < 10F; t += 0.25F)
        {
            float stepped = StepClock.stepped(t, 3F, 0.5F);

            monotonic &= stepped >= previous && stepped <= t;
            idempotent &= StepClock.stepped(stepped, 3F, 0.5F) == stepped;
            previous = stepped;
        }

        check(monotonic && idempotent, "stepping never goes forward, never goes back in time and stepping twice changes nothing");
        check(StepClock.index(0F, 2F, 0F) == 0L && StepClock.index(1.9F, 2F, 0F) == 0L && StepClock.index(2F, 2F, 0F) == 1L && StepClock.index(-0.1F, 2F, 0F) == -1L, "the index counts the steps");
        check(StepClock.index(5F, 3F, 1F) == StepClock.index(4F, 3F, 1F) && StepClock.index(5F, 3F, 1F) != StepClock.index(3.9F, 3F, 1F), "the index changes exactly where the stepped tick does");

        /* The modifier */
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        StepModifierType type = new StepModifierType();
        StepModifier modifier = (StepModifier) type.create();

        check(type.getId().equals(modifier.getType()) && type.getUiCategory() == ModifierUiCategory.TIMING, "the type creates the modifier and is in the Timing category");
        check(type.supportsScope(ModifierScope.FORM) && type.supportsScope(ModifierScope.LIMB) && !type.supportsScope(ModifierScope.REPLAY) && type.supportsClipModifiers(), "scopes are form and limb, no replay, and it works in the clip workspace");
        check(ModifierRegistry.INSTANCE.get(StepModifierType.ID) != null, "the type is registered");

        List<String> animatable = type.getAnimatableParams();

        check(animatable.get(0).equals("step") && animatable.containsAll(List.of("step", "offset", "enabled")) && animatable.containsAll(StepGroups.ALL), "the step is the first keyed parameter and every group and the offset are keyed");
        check(!type.getDopeTrackParams().contains("enabled") && type.getDopeTrackParams().size() == animatable.size() - 1, "enabled is the package row, the rest are child rows");
        check(type.getExposedVariables().size() == animatable.size(), "every keyed parameter is a declared variable");

        StepSettings defaults = modifier.settings(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F);

        check(defaults.equals(StepSettings.DEFAULT) && defaults.step() == 2F && defaults.offset() == 0F, "a new modifier steps by 2 with no offset");
        check(defaults.movement() && defaults.pose() && defaults.properties() && defaults.clip() && defaults.covers(StepGroups.MOVEMENT) && defaults.covers(StepGroups.CLIP) && !defaults.covers("nothing"), "every group is on by default and an unknown group is not covered");
        check(defaults.stepped(5.9F) == 4F, "the settings step a tick");
        check(modifier.isActive(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F), "a new modifier is active");

        modifier.muted.set(true);

        check(!modifier.isActive(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F), "a muted modifier is not active");

        modifier.muted.set(false);
        modifier.step.set(4F);
        modifier.offset.set(1F);
        modifier.groupPose.set(false);
        modifier.groupClip.set(false);

        BaseType data = modifier.toData();
        StepModifier loaded = new StepModifier();

        loaded.fromData(data);

        StepSettings loadedSettings = loaded.settings(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F);

        check(loadedSettings.step() == 4F && loadedSettings.offset() == 1F && loadedSettings.movement() && !loadedSettings.pose() && loadedSettings.properties() && !loadedSettings.clip(), "the parameters survive saving and loading");

        /* A rule drives a parameter and only the modifier it names */
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        ModifierOverrides rules = new ModifierOverrides();
        StepModifier ruled = new StepModifier();
        StepModifier other = new StepModifier();

        maps.setEvaluationOverrides(rules);
        rules.add(ruled.instanceId.get(), "step", OverrideOp.SET, 6D);
        rules.add(ruled.instanceId.get(), StepGroups.MOVEMENT, OverrideOp.SET, 0D);

        StepSettings driven = ruled.settings(ModifierKeyframeContext.FILM_REPLAY, maps, 0F);

        check(driven.step() == 6F && !driven.movement() && driven.pose(), "a rule drives the step and a group switch of the modifier");
        check(other.settings(ModifierKeyframeContext.FILM_REPLAY, maps, 0F).equals(StepSettings.DEFAULT), "a rule on one modifier does not touch another");

        rules.add(ruled.instanceId.get(), "enabled", OverrideOp.SET, 0D);

        check(!ruled.isActive(ModifierKeyframeContext.FILM_REPLAY, maps, 0F) && other.isActive(ModifierKeyframeContext.FILM_REPLAY, maps, 0F), "a rule can switch the modifier off");

        /* The time in the order of the stack */
        ModifierKeyframeContext film2 = ModifierKeyframeContext.FILM_REPLAY;
        StepModifier first = new StepModifier();
        GlintModifier before = new GlintModifier();
        GlintModifier after = new GlintModifier();

        first.step.set(4F);

        List<Modifier> stack = List.of(before, first, after);

        check(StepTimeline.hasStep(stack) && !StepTimeline.hasStep(List.of(before, after)), "a stack with a Step is told apart from one without");
        check(StepTimeline.formTime(stack, before, film2, null, 5.5F) == 5.5F, "a modifier before the Step reads the real time");
        check(StepTimeline.formTime(stack, after, film2, null, 5.5F) == 4F, "a modifier after the Step reads the stepped time");
        check(StepTimeline.formTime(stack, null, film2, null, 5.5F) == 4F, "the value itself (no modifier asked) reads the time every Step gives");

        first.groupPose.set(false);
        first.groupProperties.set(false);

        check(StepTimeline.formTime(stack, null, film2, null, 5.5F) == 5.5F, "a Step with the pose and the properties off does not step the form time");

        first.groupPose.set(true);
        first.muted.set(true);

        check(StepTimeline.formTime(stack, null, film2, null, 5.5F) == 5.5F, "a muted Step steps nothing");

        first.muted.set(false);

        StepModifier second = new StepModifier();

        second.step.set(3F);

        List<Modifier> two = List.of(first, second, after);

        check(StepTimeline.formTime(two, null, film2, null, 11.5F) == 6F && StepTimeline.formTime(two, second, film2, null, 11.5F) == 8F, "two Steps compose in order (4 then 3: 11.5 gives 8 and then 6)");

        check(StepTimeline.channelTime(stack, after, film2, null, "bodyYaw", 5.5F) == 4F && StepTimeline.channelTime(stack, after, film2, null, "sneaking", 5.5F) == 5.5F, "the Movement group steps the channels of the entity transform and no other");

        first.groupMovement.set(false);

        check(StepTimeline.channelTime(stack, after, film2, null, "bodyYaw", 5.5F) == 5.5F, "with Movement off a channel is not stepped");

        ModifierReplayBinding binding = new ModifierReplayBinding();

        binding.setKind(ModifierReplayBindingKind.NUMERIC_TRACK);
        binding.targetPath.set("bodyYaw");
        first.replayBindings.addBinding(binding);

        check(StepTimeline.channelTime(stack, after, film2, null, "bodyYaw", 5.5F) == 4F && StepTimeline.channelTime(stack, after, film2, null, "headYaw", 5.5F) == 5.5F, "a binding steps only its channel");

        StepModifier clipStep = new StepModifier();
        List<Modifier> clips = List.of(clipStep, after);

        clipStep.targetFilter.scope.set(ModifierScope.CLIP.id);
        clipStep.step.set(5F);

        check(StepTimeline.clipTime(clips, after, ModifierKeyframeContext.FILM_CLIP, null, "uid", "fov", 12F) == 10F, "the clip group steps every clip track");
        check(StepTimeline.formTime(clips, null, film2, null, 12F) == 12F && StepTimeline.channelTime(clips, null, film2, null, "bodyYaw", 12F) == 12F, "a Step of the clip workspace does not step the time of a form");

        clipStep.groupClip.set(false);

        check(StepTimeline.clipTime(clips, after, ModifierKeyframeContext.FILM_CLIP, null, "uid", "fov", 12F) == 12F, "with the clip group off a track is not stepped");

        ModifierReplayBinding clipBinding = new ModifierReplayBinding();

        clipBinding.setKind(ModifierReplayBindingKind.CLIP_NUMERIC_TRACK);
        clipBinding.targetPath.set("fov");
        clipBinding.clipId.set("uid");
        clipStep.replayBindings.addBinding(clipBinding);

        check(StepTimeline.clipTime(clips, after, ModifierKeyframeContext.FILM_CLIP, null, "uid", "fov", 12F) == 10F
            && StepTimeline.clipTime(clips, after, ModifierKeyframeContext.FILM_CLIP, null, "uid", "yaw", 12F) == 12F
            && StepTimeline.clipTime(clips, after, ModifierKeyframeContext.FILM_CLIP, null, "other", "fov", 12F) == 12F, "a clip binding steps its track of its clip only");

        /* The properties of the form and the movement of the entity */
        StepModifier props = new StepModifier();
        List<Modifier> propStack = List.of(props, after);

        props.step.set(4F);
        props.groupPose.set(false);

        check(StepTimeline.propertyTime(propStack, null, film2, null, false, "", null, null, 5.5F) == 4F && StepTimeline.propertyTime(propStack, null, film2, null, true, "", null, null, 5.5F) == 5.5F, "the Properties group steps the properties and the Pose group the poses, each one alone");

        props.groupProperties.set(false);

        ModifierReplayBinding valueBinding = new ModifierReplayBinding();

        valueBinding.setKind(ModifierReplayBindingKind.FORM_VALUE);
        valueBinding.targetPath.set("transform");
        props.replayBindings.addBinding(valueBinding);

        check(StepTimeline.hasPropertyBinding(propStack) && !StepTimeline.hasPropertyBinding(List.of(after)), "a binding on a property of the form is found");
        check(StepTimeline.propertyTime(propStack, null, film2, null, false, "", "transform", null, 5.5F) == 4F && StepTimeline.propertyTime(propStack, null, film2, null, false, "", "color", null, 5.5F) == 5.5F && StepTimeline.propertyTime(propStack, null, film2, null, false, "", null, null, 5.5F) == 5.5F, "a binding steps only its property");

        ModifierReplayBinding poseBinding = new ModifierReplayBinding();

        poseBinding.setKind(ModifierReplayBindingKind.POSE_TRACK);
        poseBinding.targetPath.set("pose");
        poseBinding.bones.set(Set.of("arm"));
        props.replayBindings.addBinding(poseBinding);

        check(StepTimeline.propertyTime(propStack, null, film2, null, true, "", "pose", "arm", 5.5F) == 4F && StepTimeline.propertyTime(propStack, null, film2, null, true, "", "pose", "leg", 5.5F) == 5.5F, "a binding on a pose steps its bones only");

        check(StepTimeline.channelCovered(stack, film2, null, "bodyYaw", 5F) && StepTimeline.channelCovered(List.of(new StepModifier()), film2, null, "bodyYaw", 5F) && !StepTimeline.channelCovered(List.of(new StepModifier()), film2, null, "sneaking", 5F), "a channel is covered by Movement or a binding");

        /* The Limb scope narrows the Pose group to the chosen bones */
        StepModifier limbs = new StepModifier();
        List<Modifier> limbStack = List.of(limbs);

        limbs.step.set(4F);
        limbs.targetFilter.scope.set(ModifierScope.LIMB.id);
        limbs.targetFilter.targets.set(Set.of("limb/arm"));

        check(StepTimeline.propertyTime(limbStack, null, film2, null, true, "", null, "arm", 5.5F) == 4F, "in the Limb scope a chosen bone is stepped");
        check(StepTimeline.propertyTime(limbStack, null, film2, null, true, "", null, "leg", 5.5F) == 5.5F, "in the Limb scope a bone that is not chosen is read in real time");
        check(StepTimeline.propertyTime(limbStack, null, film2, null, true, null, null, "arm", 5.5F) == 5.5F, "in the Limb scope a pose of an unplaced nested form is not stepped");
        check(StepTimeline.propertyTime(limbStack, null, film2, null, false, "", null, null, 5.5F) == 4F, "the Properties group does not depend on the scope");

        limbs.targetFilter.targets.set(Set.of("self"));

        check(StepTimeline.propertyTime(limbStack, null, film2, null, true, "", null, "leg", 5.5F) == 4F, "choosing the form itself in the Limb scope reaches every bone");

        limbs.targetFilter.scope.set(ModifierScope.FORM.id);
        limbs.targetFilter.targets.set(Set.of());

        check(StepTimeline.propertyTime(limbStack, null, film2, null, true, "", null, "leg", 5.5F) == 4F, "in the Form scope every bone is stepped");

        /* Nested body parts: the chain of the pose is the one the limbs are written with */
        check("bp/a/bp/b/".equals(StepTimeline.limbPrefix("a/b/pose")) && "bp/a/".equals(StepTimeline.limbPrefix("a/pose")) && "".equals(StepTimeline.limbPrefix("pose")) && StepTimeline.limbPrefix(null) == null, "the chain of a pose is made of the persistent ids before the property");

        limbs.targetFilter.scope.set(ModifierScope.LIMB.id);
        limbs.targetFilter.targets.set(Set.of("bp/a/limb/arm"));

        check(StepTimeline.propertyTime(limbStack, null, film2, null, true, "bp/a/", null, "arm", 5.5F) == 4F && StepTimeline.propertyTime(limbStack, null, film2, null, true, "bp/a/", null, "leg", 5.5F) == 5.5F, "a bone of a nested body part is stepped when it is chosen");
        check(StepTimeline.propertyTime(limbStack, null, film2, null, true, "", null, "arm", 5.5F) == 5.5F && StepTimeline.propertyTime(limbStack, null, film2, null, true, "bp/b/", null, "arm", 5.5F) == 5.5F, "the same bone name of the form itself or of another body part is not");

        limbs.targetFilter.targets.set(Set.of("bp/a/self"));

        check(StepTimeline.propertyTime(limbStack, null, film2, null, true, "bp/a/", null, "leg", 5.5F) == 4F && StepTimeline.propertyTime(limbStack, null, film2, null, true, "", null, "leg", 5.5F) == 5.5F, "choosing a body part steps all its bones and not the ones of the form");

        /* Components of a form property that holds several numbers (shape keys) */
        StepModifier shapes = new StepModifier();
        List<Modifier> shapeStack = List.of(shapes, after);
        ModifierReplayBinding shapeBinding = new ModifierReplayBinding();

        shapes.step.set(4F);
        shapes.groupProperties.set(false);
        shapeBinding.setKind(ModifierReplayBindingKind.FORM_VALUE);
        shapeBinding.targetPath.set("shape_keys");
        shapeBinding.channels.set(Set.of("smile"));
        shapes.replayBindings.addBinding(shapeBinding);

        check(StepTimeline.propertyComponentTime(shapeStack, film2, null, "shape_keys", "smile", 5.5F) == 4F && StepTimeline.propertyComponentTime(shapeStack, film2, null, "shape_keys", "frown", 5.5F) == 5.5F, "a binding on a shape key of a form property steps that shape key only");
        check(StepTimeline.propertyTime(shapeStack, null, film2, null, false, "", "shape_keys", null, 5.5F) == 5.5F, "the whole property is not stepped when only a shape key is bound");

        shapes.groupProperties.set(true);

        check(StepTimeline.propertyComponentTime(shapeStack, film2, null, "shape_keys", "frown", 5.5F) == 4F, "the Properties group steps every shape key");

        /* The copies of a Trail: generated at the stepped time of the body, all at once, never ahead of it */
        StepModifier lead = new StepModifier();
        List<Modifier> leadStack = List.of(lead);

        lead.step.set(4F);

        boolean never = true;
        boolean together = true;
        float lastBody = Float.NaN;
        float lastCopy = Float.NaN;

        for (float now = 8F; now < 20F; now += 0.25F)
        {
            float body = StepTimeline.leadTime(leadStack, film2, null, now);
            float copy = StepTimeline.channelTime(leadStack, null, film2, null, "x", body - 1.3F);

            never &= copy <= body && body <= now;

            if (body == lastBody)
            {
                together &= copy == lastCopy;
            }

            lastBody = body;
            lastCopy = copy;
        }

        check(never, "a copy at a lag is read at or before the stepped time of the body, which is not after the real time");
        check(together, "the copies do not move while the body is held: they change together when it steps");
        check(StepTimeline.leadTime(List.of(after), film2, null, 5.5F) == 5.5F, "without a Step the lead time is the real time");

        /* The history of a Trail has to reach back as far as the stepped time can be behind */
        boolean reaches = true;

        for (float now = 8F; now < 20F; now += 0.25F)
        {
            reaches &= now - StepTimeline.leadTime(leadStack, film2, null, now) <= StepTimeline.leadLag(leadStack, film2, null, now);
        }

        check(reaches && StepTimeline.leadLag(List.of(after), film2, null, 5F) == 0F, "the lag of the stepped time never exceeds what the history is extended by, and there is none without a Step");

        lead.groupMovement.set(false);
        lead.groupPose.set(false);
        lead.groupProcedural.set(true);
        lead.groupProperties.set(false);
        lead.groupTransform.set(true);
        check(StepTimeline.transformTime(leadStack, film2, null, null, 5.5F) < 5.5F && StepTimeline.propertyTime(leadStack, null, film2, null, false, "", null, null, 5.5F) == 5.5F, "the Transform group steps the transform tracks apart from the other properties");
        lead.groupTransform.set(false);
        check(StepTimeline.transformTime(leadStack, film2, null, null, 5.5F) == 5.5F, "with the Transform group off the transform tracks are read in real time");

        check(StepTimeline.proceduralCovered(leadStack, film2, null, 5.5F) && StepTimeline.proceduralTime(leadStack, null, film2, null, "", null, 5.5F) != 5.5F
            && StepTimeline.propertyTime(leadStack, null, film2, null, true, "", null, "arm", 5.5F) == 5.5F, "the Procedural group steps the procedural animation and not the keyed pose");

        lead.groupTextures.set(true);
        check(StepTimeline.texturesCovered(leadStack, film2, null, 5.5F) && Math.floor(StepTimeline.textureTime(leadStack, film2, null, 5.5F)) < Math.floor(5.5F) + 1, "the Textures group steps the frame of the animated textures");
        lead.groupTextures.set(false);
        check(!StepTimeline.texturesCovered(leadStack, film2, null, 5.5F) && StepTimeline.textureTime(leadStack, film2, null, 5.5F) == 5.5F, "with the Textures group off the textures are read in real time");

        lead.groupProcedural.set(false);
        lead.groupPhysics.set(true);
        check(StepTimeline.physicsTime(leadStack, film2, null, "", "bone", 5.5F) < 5.5F && StepTimeline.proceduralTime(leadStack, null, film2, null, "", null, 5.5F) == 5.5F, "the Physics group steps the physics apart from the procedural animation");
        lead.groupPhysics.set(false);
        check(StepTimeline.physicsTime(leadStack, film2, null, "", "bone", 5.5F) == 5.5F, "with the Physics group off the physics run in real time");
        lead.groupProcedural.set(false);
        check(!StepTimeline.proceduralCovered(leadStack, film2, null, 5.5F) && StepTimeline.proceduralTime(leadStack, null, film2, null, "", null, 5.5F) == 5.5F, "with the Procedural group off nothing procedural is stepped");


        check(StepTimeline.leadTime(leadStack, film2, null, 5.5F) == 5.5F, "a Step that covers nothing does not step the lead time");

        /* A paused film shows its tick without the partial part: the history of the copies keeps its past */
        TimedHistory<Double> history = new TimedHistory<>(10D, 4D, 100);

        for (double t = 0D; t <= 5.6D; t += 0.5D)
        {
            history.record(t, t);
        }

        history.record(5D, 5D);

        check(history.covers(1D) && history.covers(4.5D) && history.sample(2D, (a, b, x) -> a) != null, "a step back within the same tick keeps the past of the history");
        check(history.lastTime() == 5D && !history.covers(5.6D), "and drops only the samples that are in the future");

        history.record(1D, 1D);

        check(history.firstTime() == 1D && history.lastTime() == 1D, "a rewind of more than a tick restarts the history, as before");

        /* What a modifier below the Steps reads: only the Steps above it */
        StepModifier above = new StepModifier();
        StepModifier below = new StepModifier();

        above.step.set(4F);
        below.step.set(3F);

        List<Modifier> ordering = List.of(above, before, below);

        check(StepTimeline.leadTime(ordering, before, film2, null, 11.5F) == 8F, "a modifier between two Steps reads only the first one");
        check(StepTimeline.leadTime(ordering, above, film2, null, 11.5F) == 11.5F, "a modifier above every Step reads the real time");
        check(StepTimeline.leadTime(ordering, null, film2, null, 11.5F) == StepTimeline.leadTime(ordering, film2, null, 11.5F), "no modifier asked is every Step");

        /* The lag a Trail has to cover is the one of the Steps above it only */
        check(StepTimeline.leadLag(ordering, before, film2, null, 11.5F) < StepTimeline.leadLag(ordering, null, film2, null, 11.5F) && StepTimeline.leadLag(ordering, above, film2, null, 11.5F) == 0F, "the lag counts only the Steps above the modifier that asks");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("StepCheck OK");
    }
}
