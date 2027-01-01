package mchorse.bbs_mod.film;

import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;
import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.mob.MobStepGroup;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTable;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTargets;
import mchorse.bbs_mod.modifiers.effects.InstanceDrawState;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.modifiers.runtime.ModifierTimeline;
import mchorse.bbs_mod.modifiers.runtime.ProceduralSplit;
import mchorse.bbs_mod.modifiers.step.StepProperties;
import mchorse.bbs_mod.modifiers.trail.CopyAdapters;
import mchorse.bbs_mod.modifiers.trail.CopyEnvironment;
import mchorse.bbs_mod.modifiers.trail.CopyGroups;
import mchorse.bbs_mod.modifiers.trail.CopyInstance;
import mchorse.bbs_mod.modifiers.trail.CopyLimbFilter;
import mchorse.bbs_mod.modifiers.trail.CopyMoves;
import mchorse.bbs_mod.modifiers.trail.CopyNesting;
import mchorse.bbs_mod.modifiers.trail.CopyReach;
import mchorse.bbs_mod.modifiers.trail.CopyRenderer;
import mchorse.bbs_mod.modifiers.trail.CopySource;
import mchorse.bbs_mod.modifiers.trail.CopyTiming;
import mchorse.bbs_mod.modifiers.trail.CopyTravels;
import mchorse.bbs_mod.modifiers.trail.ItemTimeShift;
import mchorse.bbs_mod.modifiers.trail.MobAnimationState;
import mchorse.bbs_mod.modifiers.trail.TrailFilmAxes;
import mchorse.bbs_mod.modifiers.trail.TrailLimbTravel;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.LightType;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Draws the copies of a Trail around a replay's form in the film view (adapter
 * of {@link TrailPlanner}). The planner says which time each copy shows; here
 * the film is re-evaluated at that time (form properties, modifiers, entity
 * position and angles, all from the replay's keys), the form is drawn tinted
 * with the copy's opacity, and the present is put back. Copies are drawn from
 * the oldest to the newest, before the original, so the original stays on top.
 *
 * <p>Limits of this adapter: copies are re-evaluated (exact for keyed state,
 * without simulated IK / physics history); anchors to other entities are not
 * applied to copies; every modifier (before and after the Trail) is evaluated at
 * the copy's time; live forms and the form editor are not covered yet.</p>
 */
public final class CopyFilmRenderer
{
    private static final String[] MOVEMENT_CHANNELS = {"x", "y", "z", "yaw", "pitch", "headYaw", "bodyYaw"};

    /**
     * The time each group of the actor is at now, with the Steps that hold it.
     *
     * @param held whether its movement is held. Where the copies are follows it: when it is not (Movement off) it is read at the real time, and only the rest steps
     */
    private record Moments(boolean held, float pose, float properties, float transform)
    {
        private static Moments of(Replay replay, Form form, float now)
        {
            ReplayKeyframes.ChannelTime movement = FilmModifierPlayback.movementTime(replay, form);
            boolean held = false;

            for (String channel : MOVEMENT_CHANNELS)
            {
                held |= movement.steps(channel, now);
            }

            return new Moments(
                held, FilmModifierPlayback.poseTime(replay, form, now), FilmModifierPlayback.propertiesTime(replay, form, now), FilmModifierPlayback.transformTime(replay, form, now)
            );
        }
    }

    /**
     * The copies of a source at a moment of the film.
     *
     * @param axes     what the generators measure their way on
     * @param plan     the copies, the original first
     * @param shown    what they show of the actor, or {@code null} for everything
     * @param lead     the time they start from, which a Step can hold
     * @param window   how far back they reach, in ticks
     * @param measured whether they look at how far the limbs went
     * @param moves    leaves out of each one what did not move, or {@code null}
     */
    private record Pass(
        CopySource source, CopyTravels axes, CopyEnvironment environment, List<CopyInstance> plan, CopyReach shown, float lead, double window, boolean measured, CopyMoves moves
    )
    {
        private static Pass of(CopySource source, FilmControllerContext context, Form form, boolean moves, float now)
        {
            Replay replay = context.replay;
            ModifierKeyframeMaps maps = replay.modifierKeyframes;

            source.prepare(ModifierKeyframeContext.FILM_REPLAY, maps, now);

            CopyTravels axes = new CopyTravels((t, distance) -> TrailFilmAxes.axis(replay, t, ModifierKeyframeContext.FILM_REPLAY, distance), source.generators(), maps);
            CopyEnvironment environment = new CopyEnvironment(
                axes,
                CopyAdapters.formSize(source.form()),
                FilmObjectOffsets.of(replay, context.entity, context.entities, context.transition),
                TrailFilmAxes.path(replay, ModifierKeyframeContext.FILM_REPLAY)
            ).with(source.form(), CopyAdapters.BONES);
            boolean measured = moves && !axes.isEmpty();

            if (measured)
            {
                axes.open();
            }

            List<CopyNesting.Level> levels = levels(source, maps, environment, now);
            /* With a Step Interpolation the copies are generated at the stepped time of the body: they all change when it steps */
            ModifierTimeline timeline = ModifierTimeline.of(source.ordered(), ModifierKeyframeContext.FILM_REPLAY, maps);
            float lead = timeline.timeOf(TimeTarget.ANY, now, source.generator().modifier());

            return new Pass(
                source, axes, environment, CopyNesting.plan(levels, lead), CopyLimbFilter.reach(source, source.generator(), form, ModifierKeyframeContext.FILM_REPLAY, maps, now), lead,
                /* They start from the stepped time, which can be behind now by a step: the past has to reach back that much more */
                CopyNesting.window(levels) + timeline.lagOf(TimeTarget.ANY, now, source.generator().modifier()), measured, null
            );
        }

        private static List<CopyNesting.Level> levels(CopySource source, ModifierKeyframeMaps maps, CopyEnvironment environment, float now)
        {
            return CopyAdapters.levels(source.generators(), source.ordered(), ModifierKeyframeContext.FILM_REPLAY, maps, 0D, now, true, environment);
        }

        /** @return how far back the way of the limbs is needed, in ticks */
        private float travel()
        {
            return this.measured ? (float) Math.min(TrailLimbTravel.MAX_WINDOW, this.window + TrailLimbTravel.MARGIN) : 0F;
        }

        /** @return the same once the way of the limbs is known */
        private Pass measure(Form form, FilmMotion motion, ModifierKeyframeMaps maps, float now)
        {
            if (!this.measured)
            {
                return this;
            }

            this.source.prepare(ModifierKeyframeContext.FILM_REPLAY, maps, now);
            this.axes.measure(this.source, form, ModifierKeyframeContext.FILM_REPLAY, maps, now, (bones, frame, cut) -> motion.travel(this.travel(), bones, frame, cut));

            CopyMoves moves = CopyMoves.of(this.source, form, this.shown, CopyAdapters.BONES, motion.moves(), this.window, ModifierKeyframeContext.FILM_REPLAY, maps, now);
            CopyEnvironment environment = this.environment.with(moves);

            return new Pass(this.source, this.axes, environment, CopyNesting.plan(levels(this.source, maps, environment, now), this.lead), this.shown, this.lead, this.window, true, moves);
        }

        /** @return the ones to draw, the oldest first: the newest copies and the original end up on top */
        private List<CopyInstance> drawn()
        {
            List<CopyInstance> drawn = new ArrayList<>();

            for (int i = this.shown != null && this.shown.isEmpty() ? 0 : this.plan.size() - 1; i >= 1; i--)
            {
                CopyInstance instance = this.plan.get(i);

                if (instance.visible() && instance.alpha() > 0.001D)
                {
                    drawn.add(instance);
                }
            }

            return drawn;
        }
    }

    private CopyFilmRenderer()
    {
    }

    /**
     * @param form   the entity's form (the one the original is about to draw)
     * @param motion the motion of the original, which its copies have at their own moment; {@code null} when nothing asks for it
     * @param actor  where the original is drawn, without its groups
     * @param cx     camera position the film matrices are relative to (or the relative-mode origin)
     */
    static void renderCopies(FilmControllerContext context, Form form, FilmMotion motion, Matrix4f actor, double cx, double cy, double cz, boolean relative)
    {
        Replay replay = context.replay;
        IEntity entity = context.entity;
        /* The draws of the film have an animation tick; the actors (drawn with the sample of the film) have the step tick */
        float tick = Float.isNaN(context.animationTick) ? context.stepTick : context.animationTick;

        if (replay == null || entity == null || context.map != null || Float.isNaN(tick)
            || !ModifiersFeatures.isEnabled() || context.stack == null)
        {
            return;
        }

        float now = tick + context.transition;
        ModifierKeyframeMaps maps = replay.modifierKeyframes;
        List<CopySource> sources = CopySource.of(form, replay.contextModifiers, ModifierKeyframeContext.FILM_REPLAY, maps, now);

        if (sources.isEmpty())
        {
            CopyAdapters.clearBake(form);

            return;
        }

        /* Copies read the baked poses; only the original's draw (after them) records. */
        CopyAdapters.disarmBake(form);

        List<Pass> passes = new ArrayList<>();
        double window = 0D;

        for (CopySource source : sources)
        {
            Pass pass = Pass.of(source, context, form, motion != null, now);

            passes.add(pass);
            window = Math.max(window, pass.window());
        }

        Moments moments = Moments.of(replay, form, now);
        FilmEntityState saved = FilmEntityState.capture(entity);
        HeldState items = HeldState.capture(entity);
        CopyGroups groups = CopyGroups.of(ReplayGroups.getTransform(replay), actor, now);

        if (motion != null)
        {
            /* What is not known of the past is worked out once, for all of them */
            Set<Double> times = new TreeSet<>();
            float travel = 0F;

            for (Pass pass : passes)
            {
                pass.drawn().forEach((instance) -> times.add(instance.poseTime(pass.lead())));
                travel = Math.max(travel, pass.travel());
            }

            motion.find(times, travel);
            passes.replaceAll((pass) -> pass.measure(form, motion, maps, now));
        }

        /* The copies write their own angle offsets on the frame; the original's is put back afterwards, for its bake */
        EntityAngleOffsets originalOffsets = form.modifierPlayback.getReplayAngleOffsets();
        ConstraintTargets targets = form.modifierPlayback.getConstraintTargets();
        ConstraintTargets.Actors originalTargets = targets.getActors();

        try
        {
            for (Pass pass : passes)
            {
                for (CopyInstance instance : pass.drawn())
                {
                    CopyMoves.Seen seen = pass.moves() == null ? new CopyMoves.Seen(instance, pass.shown()) : pass.moves().see(instance, pass.lead());

                    if (seen.reach() == null || !seen.reach().isEmpty())
                    {
                        drawCopy(context, form, motion, saved, groups, pass, sources, seen, moments, cx, cy, cz, relative, now);
                    }
                }
            }
        }
        finally
        {
            saved.restore(entity);
            items.restore(entity);
            FilmModifierPlayback.applyProperties(replay, form, now);
            FilmModifierPlayback.apply(form, replay, now);
            form.modifierPlayback.setReplayAngleOffsets(originalOffsets);
            targets.setActors(originalTargets);
            CopyAdapters.armBake(form, now, window);
            MotionBakes.reach(form, window);
            CopyAdapters.armPoseResultSide(form, sources);
        }
    }

    /**
     * The bones of a mob that a Step in the Limb scope shows at another time than the rest: a copy replays, for each group, the animation the
     * mob had at the time of that group (the shift of the pose of the copy plus how far the group is from the whole form).
     */
    private static List<MobStepGroup> copyGroups(Form form, Replay replay, float now, float time, float poseShift)
    {
        if (!(form instanceof MobForm))
        {
            return null;
        }

        ProceduralSplit split = FilmModifierPlayback.proceduralSplit(replay, form, FormUtilsClient.getBones(form), now);
        List<MobStepGroup> groups = new ArrayList<>();

        for (Map.Entry<Float, Set<String>> entry : split.bones().entrySet())
        {
            MobAnimationState state = CopyAdapters.mobStateAt(form, time + poseShift + (entry.getKey() - split.formTime()));

            if (state != null)
            {
                groups.add(new MobStepGroup(entry.getValue(), null, state));
            }
        }

        return groups;
    }

    private static void drawCopy(
        FilmControllerContext context,
        Form form,
        FilmMotion motion,
        FilmEntityState present,
        CopyGroups groups,
        Pass pass,
        List<CopySource> sources,
        CopyMoves.Seen seen,
        Moments moments,
        double cx,
        double cy,
        double cz,
        boolean relative,
        float now
    )
    {
        Replay replay = context.replay;
        IEntity entity = context.entity;
        CopySource source = pass.source();
        CopyInstance instance = seen.instance();
        CopyReach shown = seen.reach();
        float lead = pass.lead();
        float shift = moments.held() ? 0F : now - lead;
        /* Each group reads the copies at its own time: the pose and the properties are not stepped when their chip is off */
        float poseShift = moments.pose() - lead;
        float propertiesShift = moments.properties() - lead;
        float transformShift = moments.transform() - lead;
        InstanceDrawState state = CopyRenderer.stateOf(
            source.generator(), instance, source.ordered(), source.generators(), ModifierKeyframeContext.FILM_REPLAY, replay.modifierKeyframes, now
        );
        /* The place of the copy is read at its time; its pose, properties and animation at the pose time (the present for a copy that keeps only its position) */
        float time = (float) instance.time();
        float poseT = (float) instance.poseTime(lead);
        int whole = (int) Math.floor(poseT);
        /* A Step does not hold the groups, so they are read at the real time. A frozen copy of a body that is held has no other time than its own */
        float elapsed = now - lead;
        float groupT = time + (moments.held() && instance.frozen() ? 0F : elapsed);
        float shownT = instance.livePose() ? poseT + elapsed : groupT;

        /* A group that hid the actor then hides what is left of it */
        if (!GroupApplication.isVisible(replay, shownT))
        {
            return;
        }

        /* The items the copy holds, and how they animate (use, swing), are the ones of its own time, not of the form that is drawn now */
        replay.keyframes.applyHeld(whole, entity);
        /* And its age is the one the entity had then: the update of a film leaves it one past the tick */
        entity.setAge(replay.keyframes.getAge(whole) + 1);
        replay.keyframes.applyAnimationClock(whole, entity);

        /* Where an actor is held is read at the time of the copy, also by a constraint that goes after the Trail or a copy that keeps only its place */
        List<ConstraintRequest> constraints = List.of();

        if (ConstraintTable.has(form, replay.contextModifiers))
        {
            FilmModifierPlayback.apply(form, replay, time);
            constraints = ConstraintTable.of(form);
        }

        Map<Modifier, Float> ticks = CopyTiming.modifierTicks(source.ordered(), source.generators(), instance, now, ModifierKeyframeContext.FILM_REPLAY, replay.modifierKeyframes);

        /* Plain time: the copies are generated at the stepped now, each at its own lag, and hold until the body steps */
        replay.properties.applyProperties(form, poseT, 1F, (channel, pose, at) -> at + (StepProperties.isTransformChannel(channel) ? transformShift : propertiesShift));
        GroupApplication.applyOverrides(replay, form, shownT);
        FilmModifierPlayback.apply(form, replay, poseT, source, ticks, instance.context());
        /* The wall clock of a glint is put back to the moment of the copy */
        FilmModifierPlayback.setRealTick(form, now);
        CopyAdapters.setModifierTicks(form, source, ticks, instance.context());
        CopyAdapters.setResultSide(form, source, sources);
        /* The original is drawn at the interpolation between the previous tick and the current one of its entity, which is one tick behind the
         * film time (the live copies subtract it too): reading the movement at the time of the copy would put a copy that has just been
         * generated one tick of movement ahead of the form it comes from. The tracks a Replay modifier is bound to are the exception: the
         * original has them written at the film time (see BaseFilmController), so the copies read those at the time of the copy */
        Set<String> bound = FilmModifierPlayback.entityTransformTracks(replay);

        FilmModifierPlayback.applyEntityTransformOverlays(entity, replay, time + shift - 1F);

        if (!bound.isEmpty())
        {
            FilmModifierPlayback.applyEntityTransformOverlays(entity, replay, time + shift, bound);
        }

        if (instance.followsPosition())
        {
            /* The pose of its moment, but it travels with the form (and turns with it for follow rotation). */
            present.follow(entity, instance.followsRotation(), context.transition);
        }

        /* The copy of a body part is moved where it hangs, and the actor stays where it was */
        double moveX = source.isRoot() ? state.translateX() : 0D;
        double moveY = source.isRoot() ? state.translateY() : 0D;
        double moveZ = source.isRoot() ? state.translateZ() : 0D;
        double x = entity.getX() + moveX;
        double y = entity.getY() + moveY;
        double z = entity.getZ() + moveZ;
        BlockPos pos = BlockPos.ofFloored(x, y + 0.5D, z);
        int sky = entity.getWorld().getLightLevel(LightType.SKY, pos);
        int torch = entity.getWorld().getLightLevel(LightType.BLOCK, pos);
        int light = LightmapTextureManager.pack(torch, sky);
        int overlay = OverlayTexture.packUv(OverlayTexture.getU(0F), OverlayTexture.getV(entity.getHurtTimer() > 0));
        Matrix4f target = BaseFilmController.getMatrixForRenderWithRotation(
            entity, cx - moveX, cy - moveY, cz - moveZ, 0F
        );

        if (!relative)
        {
            /* Anchored forms (to a bone of another entity) keep their anchor for the copies too. */
            FilmAnchorResolver places = new FilmAnchorResolver(context.entities, cx, cy, cz, 0F).at(replay, time);
            Pair<Matrix4f, Float> anchored = FilmEntityRenderer.getTotalMatrix(places, form.getHold().with(constraints), target);

            if (anchored.a != null)
            {
                Vector3f moved = anchored.a.getTranslation(new Vector3f());
                Vector3f base = target.getTranslation(new Vector3f());

                x += moved.x - base.x;
                y += moved.y - base.y;
                z += moved.z - base.z;
                target = anchored.a;
            }

            target = groups.place(target, instance, groupT);
            /* What its body parts and bones follow is measured from where the copy is */
            FilmConstraintTargets.set(form, places, target);
        }
        else
        {
            target = groups.place(target, instance, groupT);
        }

        MatrixStack stack = context.stack;
        CopyLimbFilter limbs = CopyLimbFilter.apply(shown);

        stack.push();

        if (relative)
        {
            stack.peek().getPositionMatrix().rotate(context.camera.getRotation());
            stack.peek().getNormalMatrix().rotate(context.camera.getRotation());
        }

        MatrixStackUtils.multiply(stack, target);

        Matrix4f actor = new Matrix4f(stack.peek().getPositionMatrix());

        CopyRenderer.place(stack, source, state);

        FormRenderingContext formContext = new FormRenderingContext()
            .set(FormRenderType.ENTITY, entity, stack, light, overlay, poseT - whole)
            .camera(context.camera)
            .animationTick(whole);

        formContext.cameraRelative = relative;
        CopyRenderer.configure(formContext, context.color, source, state, CopyAdapters.bakedAt(form, poseT + poseShift, shown, instance.livePose()), shown);
        formContext.mobStates = CopyAdapters.mobStatesAt(form, poseT + poseShift, instance.livePose());
        formContext.stepGroups(copyGroups(form, replay, now, poseT, poseShift));

        /* The animated items it holds are as far behind as its pose */
        float itemShift = ItemTimeShift.begin(now - (poseT + poseShift));
        long itemFreeze = instance.frozen() && !instance.livePose() ? ItemTimeShift.beginFrozen(instance.time()) : ItemTimeShift.frozenKey();

        if (motion != null)
        {
            motion.beginCopy(instance.poseTime(lead), CopyRenderer.motionOf(instance, actor, stack));
        }

        try
        {
            FormUtilsClient.render(form, formContext);
        }
        finally
        {
            MotionBakes.end(form);
            ItemTimeShift.end(itemShift);
            ItemTimeShift.endFrozen(itemFreeze);
            limbs.restore();
        }

        stack.pop();

        /* The round shadow is of the whole form: under a copy of a limb it would be one more on the one the form has */
        if (!relative && state.shadow() && shown == pass.shown() && (context.shadowRadius > 0F || context.shadowRadiusZ > 0F))
        {
            stack.push();
            stack.translate(x + context.shadowOffsetX - cx, y - cy, z + context.shadowOffsetZ - cz);
            ModelBlockEntityRenderer.renderShadow(
                context.consumers, stack, context.transition, x + context.shadowOffsetX, y, z + context.shadowOffsetZ, 0F, context.shadowOffsetY, 0F,
                context.shadowRadius, context.shadowRadiusZ, (float) state.alpha() * context.shadowOpacity
            );
            stack.pop();
        }
    }

    /** What the entity holds and wears, and the animation state of those items, to put back after the copies replayed them at their time. */
    private record HeldState(ItemStack[] stacks, PlayerAnimationState animation, int age, float animationShift, float animationSpeed)
    {
        private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
        };

        static HeldState capture(IEntity entity)
        {
            ItemStack[] stacks = new ItemStack[SLOTS.length];

            for (int i = 0; i < SLOTS.length; i++)
            {
                stacks[i] = entity.getEquipmentStack(SLOTS[i]);
            }

            StubEntity stub = entity instanceof StubEntity value ? value : null;

            return new HeldState(stacks, entity.getPlayerAnimationState(), entity.getAge(),
                stub == null ? 0F : stub.getAnimationShift(), stub == null ? 1F : stub.getAnimationSpeed());
        }

        void restore(IEntity entity)
        {
            for (int i = 0; i < SLOTS.length; i++)
            {
                entity.setEquipmentStack(SLOTS[i], this.stacks[i]);
            }

            entity.setPlayerAnimationState(this.animation);
            entity.setAge(this.age);

            if (entity instanceof StubEntity stub)
            {
                stub.setAnimationClock(this.animationShift, this.animationSpeed);
            }
        }
    }
}
