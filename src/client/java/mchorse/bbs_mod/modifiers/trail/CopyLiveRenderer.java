package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.mob.MobStepGroup;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.InstanceDrawState;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.modifiers.motion.MotionScene;
import mchorse.bbs_mod.modifiers.runtime.ProceduralSplit;
import mchorse.bbs_mod.modifiers.step.StepLiveHold;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Trail copies on live entities (a morphed player, selector entities). There is
 * nothing to re-evaluate, so the entity's position and body yaw are recorded
 * every game tick ({@link TrailLiveState}) and a copy is drawn where the entity
 * was {@code delay} ticks ago; copies that reach back before the recording
 * began stay hidden and fade in. The form's modifiers are evaluated at the
 * copy's time (a Shake before the Trail trails behind itself). The form's own
 * properties and animation are not delayed: a copy has the present pose at the
 * past place. Freeze snapshots work the same way (the place where the snapshot
 * was taken). Copies are drawn oldest first, before the original.
 */
public final class CopyLiveRenderer
{
    private CopyLiveRenderer()
    {
    }

    /**
     * Records the entity's pose and draws the copies. Call it with the matrix
     * stack at the entity's origin (before the body rotation of the original).
     *
     * @param base context of the original draw (copied for each copy)
     */
    public static void renderCopies(Form form, FormRenderingContext base, LivingEntity living, MatrixStack stack, float partial, StepLiveHold.Plan hold)
    {
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);

        if (form == null || renderer == null || base.isPicking() || !ModifiersFeatures.isEnabled())
        {
            return;
        }

        float clock = living.age + partial;
        List<CopySource> sources = CopySource.of(form, null, ModifierKeyframeContext.FORM_DEFAULTS, null, clock);

        forget(form, sources);

        if (sources.isEmpty())
        {
            CopyAdapters.clearBake(form);

            return;
        }

        CopyAdapters.disarmBake(form);

        double window = 0D;

        for (CopySource source : sources)
        {
            window = Math.max(window, renderCopies(form, source, sources, base, living, stack, partial, hold));
        }

        CopyAdapters.armBake(form, clock, window);
        MotionBakes.reach(form, window);
        CopyAdapters.armPoseResultSide(form, sources);
    }

    /** The past of the actor is kept by each form that copies something of it, for as long as it does. */
    private static void forget(Form form, List<CopySource> sources)
    {
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);

        if (renderer != null && sources.stream().noneMatch((source) -> source.form() == form))
        {
            renderer.trailLive.reset();
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                forget(part.getForm(), sources);
            }
        }
    }

    /** @return how far back the poses of the actor are needed for them, in ticks */
    private static double renderCopies(
        Form form, CopySource source, List<CopySource> sources, FormRenderingContext base, LivingEntity living, MatrixStack stack, float partial, StepLiveHold.Plan hold
    )
    {
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(source.form());

        if (renderer == null)
        {
            return 0D;
        }

        TrailLiveState state = renderer.trailLive;
        List<Modifier> ordered = source.ordered();
        List<CopyGenerator> trails = source.generators();
        float clock = living.age + partial;

        /* The position the original is drawn at is the interpolation up to tick age - 1 + partial. */
        float now = living.age - 1F + partial;
        CopyGenerator generator = source.generator();
        CopyTravels axes = new CopyTravels((t, distance) -> distance ? state.pathAxis() : constantDensity(t), trails, null);
        CopyEnvironment environment = new CopyEnvironment(axes, CopyAdapters.formSize(source.form()), null).with(source.form(), CopyAdapters.BONES);
        List<CopyNesting.Level> levels = CopyAdapters.levels(
            trails, ordered, ModifierKeyframeContext.FORM_DEFAULTS, null, state.firstAge(), now, true, environment
        );
        double window = CopyNesting.window(levels);

        /* The copies start from the stepped time, which can be behind now by a step: the history has to reach back that much more */
        if (hold != null)
        {
            window += hold.lag(clock, null);
        }
        Transform offset = form.transform.get();

        state.record(living.age, living.getX(), living.getY(), living.getZ(), living.bodyYaw, (int) Math.ceil(window));

        if (base.entity != null)
        {
            state.recordHeld(living.age, base.entity);
        }

        state.recordPath(
            living.age, living.getX() + offset.translate.x, living.getY() + offset.translate.y,
            living.getZ() + offset.translate.z, generator.cutDistance()
        );

        if (!axes.isEmpty())
        {
            float travel = (float) Math.min(TrailLimbTravel.MAX_WINDOW, window + TrailLimbTravel.MARGIN);

            /* The motion is kept on the clock of the entity, one tick ahead of the one of the copies */
            axes.measure(source, form, ModifierKeyframeContext.FORM_DEFAULTS, null, clock, (bones, frame, cut) -> MotionBakes.travel(form, MotionScene.live(clock), travel, bones, frame, cut, now - clock));
        }

        CopyReach reach = CopyLimbFilter.reach(source, generator, form, ModifierKeyframeContext.FORM_DEFAULTS, null, clock);
        CopyMotion motion = axes.isEmpty() ? null : MotionBakes.moves(form, MotionScene.live(clock), now - clock);
        CopyMoves moved = motion == null ? null : CopyMoves.of(source, form, reach, CopyAdapters.BONES, motion, window, ModifierKeyframeContext.FORM_DEFAULTS, null, now);

        /* The first age may have moved with the record: plan with the final one. */
        levels = CopyAdapters.levels(trails, ordered, ModifierKeyframeContext.FORM_DEFAULTS, null, state.firstAge(), now, true, environment.with(moved));

        TrailSampler<double[]> sampler = new TrailSampler<>(state.history(), TrailLiveState.BLEND, null);
        /* With a Step Interpolation the copies are generated at the stepped time of the body: they all change when it steps */
        /* The Steps after the Trail count too: the fade of the copies (by distance, entry, transition) is planned at that time, so it changes
         * with the body at each step instead of following the real clock */
        float lead = hold == null ? now : hold.time(now, null);
        List<CopyInstance> plan = CopyNesting.plan(levels, lead);
        /* Where the copies are follows the movement: when it is not held (Movement off) it is read at the real time, only the pose steps */
        float shift = hold == null ? 0F : hold.positionShift(now, null);
        /* The baked pose of a copy is read at the real clock minus its delay plus this: the stepped time of the pose minus the real now */
        float poseShift = hold == null ? 0F : hold.poseShift(now, null) + (lead - now);
        double curX = Lerps.lerp(living.lastX, living.getX(), partial);
        double curY = Lerps.lerp(living.lastY, living.getY(), partial);
        double curZ = Lerps.lerp(living.lastZ, living.getZ(), partial);
        double curYaw = Lerps.lerp(living.lastBodyYaw, living.bodyYaw, partial);

        /* With a Step Interpolation the body is drawn at its held position and angle: the copies that travel with the form go there.
         * The other copies stay at the absolute positions of the past (the stack is at the real position of the entity). */
        double heldX = hold == null ? curX : hold.x(curX);
        double heldY = hold == null ? curY : hold.y(curY);
        double heldZ = hold == null ? curZ : hold.z(curZ);
        double heldYaw = hold == null ? curYaw : hold.bodyYaw(curYaw);

        /* The inventory draws the same form in another pose */
        boolean moves = MotionBakes.window(form) >= 0F && (base.entity == null || !base.entity.isRenderingInUI());

        for (int i = reach != null && reach.isEmpty() ? 0 : plan.size() - 1; i >= 1; i--)
        {
            CopyInstance instance = plan.get(i);

            if (!instance.visible() || instance.alpha() <= 0.001D)
            {
                continue;
            }

            TrailSampler.Sample<double[]> sample = sampler.sample(instance.time() + shift, state.firstAge());

            if (sample.kind() == TrailSampler.Kind.HIDDEN)
            {
                continue;
            }

            CopyMoves.Seen seen = moved == null ? new CopyMoves.Seen(instance, reach) : moved.see(instance, lead);

            if (seen.reach() != null && seen.reach().isEmpty())
            {
                continue;
            }

            double[] pose = sample.state();
            double x = instance.followsPosition() ? heldX : pose[0];
            double y = instance.followsPosition() ? heldY : pose[1];
            double z = instance.followsPosition() ? heldZ : pose[2];
            double yaw = instance.followsRotation() ? heldYaw : pose[3];

            draw(form, base, state.held(), source, sources, seen.instance(), seen.reach(), stack, clock, x - curX, y - curY, z - curZ, yaw, hold, poseShift, moves);
        }

        return window;
    }

    private static TrailAxis constantDensity(TrailModifier trail)
    {
        return trail.timeDensity.get() == 1F ? null : TrailAxis.scaled(trail.timeDensity.get());
    }

    private static void draw(
        Form form,
        FormRenderingContext base,
        TrailHistory<TrailLiveState.Held> heldHistory,
        CopySource source,
        List<CopySource> sources,
        CopyInstance instance,
        CopyReach reach,
        MatrixStack stack,
        float clock,
        double dx,
        double dy,
        double dz,
        double yaw,
        StepLiveHold.Plan hold,
        float poseShift,
        boolean moves
    )
    {
        Map<Modifier, Float> ticks = CopyTiming.modifierTicks(source.ordered(), source.generators(), instance, clock, ModifierKeyframeContext.FORM_DEFAULTS, null);
        CopyAdapters.ShiftedFrames frames = CopyAdapters.ShiftedFrames.shift(form, source, instance.context().getTimeOffset(), clock, ticks, instance.context());
        CopyAdapters.setModifierTicks(form, source, ticks, instance.context());
        CopyAdapters.setResultSide(form, source, sources);
        CopyLimbFilter limbs = CopyLimbFilter.apply(reach);
        InstanceDrawState state = CopyRenderer.stateOf(source.generator(), instance, source.ordered(), source.generators(), ModifierKeyframeContext.FORM_DEFAULTS, null, clock);
        FormRenderingContext copy = CopyAdapters.copyOf(base);

        /* The baked pose is read at the time of the Pose group, which is not always the one the copy was generated at; a copy that keeps
         * only its position reads the pose of the present, like the form (the place of the copy is sampled by the caller at its time) */
        boolean live = instance.livePose();
        double at = (live ? clock - instance.poseLag() : clock - instance.context().getTimeOffset()) + poseShift;

        CopyRenderer.configure(copy, base.color, source, state, CopyAdapters.bakedAt(form, at, reach, live), reach);
        copy.mobStates = CopyAdapters.mobStatesAt(form, at, live);

        /* The bones of a mob that a Step in the Limb scope shows at another time: the copy replays the animation of that time for them */
        if (form instanceof MobForm && hold != null)
        {
            ProceduralSplit split = hold.split(FormUtilsClient.getBones(form), clock + 1F);
            List<MobStepGroup> groups = new ArrayList<>();

            for (Map.Entry<Float, Set<String>> entry : split.bones().entrySet())
            {
                MobAnimationState animation = CopyAdapters.mobStateAt(form, at + (entry.getKey() - split.formTime()), live);

                if (animation != null)
                {
                    groups.add(new MobStepGroup(entry.getValue(), null, animation));
                }
            }

            copy.stepGroups(groups);
        }

        /* The items the copy holds and how they animate are the ones the entity had at the time of its pose, not the present ones */
        TrailLiveState.Held held = live ? null : heldHistory.sample(Math.floor(at), TrailLiveState.HELD_BLEND);
        HeldScope scope = HeldScope.open(base.entity, held);

        stack.push();
        stack.translate(dx, dy, dz);

        if (source.isRoot())
        {
            stack.translate(state.translateX(), state.translateY(), state.translateZ());
        }

        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) -yaw));

        Matrix4f actor = new Matrix4f(stack.peek().getPositionMatrix());

        CopyRenderer.place(stack, source, state);

        /* The animated items it holds are as far behind as its pose */
        float itemShift = ItemTimeShift.begin(live ? 0F : (float) (clock - at));
        long itemFreeze = instance.frozen() && !live ? ItemTimeShift.beginFrozen(instance.time()) : ItemTimeShift.frozenKey();

        if (moves)
        {
            MotionBakes.beginCopy(form, MotionScene.live(at).of(CopyRenderer.motionOf(instance, actor, stack)));
        }

        try
        {
            FormUtilsClient.render(form, copy);
        }
        finally
        {
            MotionBakes.end(form);
            ItemTimeShift.end(itemShift);
            ItemTimeShift.endFrozen(itemFreeze);
            stack.pop();
            scope.close();
            limbs.restore();
            frames.restore();
        }
    }
}
