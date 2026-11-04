package mchorse.bbs_mod.film;

import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;
import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.mob.MobStepGroup;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.InstanceDrawState;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.step.StepTimeline;
import mchorse.bbs_mod.modifiers.trail.CopyAdapters;
import mchorse.bbs_mod.modifiers.trail.CopyEnvironment;
import mchorse.bbs_mod.modifiers.trail.CopyGenerator;
import mchorse.bbs_mod.modifiers.trail.CopyInstance;
import mchorse.bbs_mod.modifiers.trail.CopyLimbFilter;
import mchorse.bbs_mod.modifiers.trail.CopyNesting;
import mchorse.bbs_mod.modifiers.trail.CopyRenderer;
import mchorse.bbs_mod.modifiers.trail.CopyTiming;
import mchorse.bbs_mod.modifiers.trail.MobAnimationState;
import mchorse.bbs_mod.modifiers.trail.TrailFilmAxes;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.LightType;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

    /*
     * Diagnostic for "the game lags with many copies": with the JVM property bbs.debug.copies (or BBS_DEBUG_COPIES=true) the time spent
     * making the plan and drawing the copies of the film is added up and printed once a second, with the number of copies.
     */
    private static final boolean DEBUG = Boolean.getBoolean("bbs.debug.copies") || "true".equalsIgnoreCase(System.getenv("BBS_DEBUG_COPIES"));
    private static long debugPlan;
    private static long debugDraw;
    private static int debugCopies;
    private static int debugCalls;
    private static long debugSince = System.nanoTime();
    /* Inside drawCopy: state and ticks, properties and modifiers, light and matrices, limb filter and setup, the draw of the form */
    private static final String[] LAPS = {"state", "properties", "apply(mods)", "overlays", "light+matrix", "limbs+setup", "render"};
    private static final long[] debugLaps = new long[LAPS.length];
    private static long debugLast;

    private static void lap(int slot)
    {
        if (DEBUG)
        {
            long now = System.nanoTime();

            debugLaps[slot] += now - debugLast;
            debugLast = now;
        }
    }

    private CopyFilmRenderer()
    {
    }

    private static void debugReport()
    {
        long now = System.nanoTime();

        if (now - debugSince < 1_000_000_000L)
        {
            return;
        }

        StringBuilder laps = new StringBuilder();

        for (int i = 0; i < LAPS.length; i++)
        {
            laps.append(String.format(" %s %.1f", LAPS[i], debugLaps[i] / 1.0E6D));
            debugLaps[i] = 0L;
        }

        String line = String.format("[copies] %d calls/s, %d copies drawn, plan %.1f ms, draw %.1f ms | in drawCopy (ms):%s",
            debugCalls, debugCopies, debugPlan / 1.0E6D, debugDraw / 1.0E6D, laps);

        System.out.println(line);

        /* TEMPORARY: also to a file, so the numbers can be read without the console */
        try
        {
            Files.writeString(
                Path.of("logs", "copies-debug.log"),
                LocalTime.now().withNano(0) + " " + line + System.lineSeparator(),
                StandardOpenOption.CREATE, StandardOpenOption.APPEND
            );
        }
        catch (IOException e)
        {}

        debugPlan = 0L;
        debugDraw = 0L;
        debugCopies = 0;
        debugCalls = 0;
        debugSince = now;
    }

    /**
     * @param form the entity's form (the one the original is about to draw)
     * @param cx   camera position the film matrices are relative to (or the relative-mode origin)
     */
    public static void renderCopies(FilmControllerContext context, Form form, double cx, double cy, double cz, boolean relative)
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
        List<Modifier> ordered = ModifierEvaluationOrder.merge(form.modifiers, replay.contextModifiers);
        List<CopyGenerator> trails = CopyAdapters.active(ordered, ModifierKeyframeContext.FILM_REPLAY, maps, now);

        if (trails.isEmpty())
        {
            CopyAdapters.clearBake(form);

            return;
        }

        /* Copies read the baked poses; only the original's draw (after them) records. */
        CopyAdapters.disarmBake(form);

        CopyGenerator generator = trails.get(0);
        List<CopyNesting.Level> levels = CopyAdapters.levels(
            trails, ordered, ModifierKeyframeContext.FILM_REPLAY, maps, 0D, now, true,
            new CopyEnvironment(
                (t, distance) -> TrailFilmAxes.axis(replay, t, ModifierKeyframeContext.FILM_REPLAY, distance),
                CopyAdapters.formSize(form),
                FilmObjectOffsets.of(replay, entity, context.entities, context.transition)
            )
        );
        /* With a Step Interpolation the copies are generated at the stepped time of the body: they all change when it steps */
        float lead = StepTimeline.leadTime(ordered, generator.modifier(), ModifierKeyframeContext.FILM_REPLAY, maps, now);
        long planStart = DEBUG ? System.nanoTime() : 0L;
        List<CopyInstance> plan = CopyNesting.plan(levels, lead);

        if (DEBUG)
        {
            debugPlan += System.nanoTime() - planStart;
            debugCalls += 1;
        }

        /* Where the copies are follows the movement: when it is not held (Movement off) it is read at the real time, only the rest steps */
        ReplayKeyframes.ChannelTime movement = FilmModifierPlayback.movementTime(replay, form);
        boolean held = false;

        for (String channel : MOVEMENT_CHANNELS)
        {
            held |= movement.steps(channel, now);
        }

        float shift = held ? 0F : now - lead;
        /* Each group reads the copies at its own time: the pose and the properties are not stepped when their chip is off */
        float poseShift = FilmModifierPlayback.poseTime(replay, form, now) - lead;
        float propertiesShift = FilmModifierPlayback.propertiesTime(replay, form, now) - lead;
        float transformShift = FilmModifierPlayback.transformTime(replay, form, now) - lead;
        EntityState saved = EntityState.capture(entity);
        Map<String, Float> weights = CopyLimbFilter.weights(generator, form, ModifierKeyframeContext.FILM_REPLAY, maps, now);

        /* The copies write their own angle offsets on the frame; the original's is put back afterwards, for its bake */
        EntityAngleOffsets originalOffsets = form.modifierPlayback.getReplayAngleOffsets();

        long drawStart = DEBUG ? System.nanoTime() : 0L;

        try
        {
            /* Oldest first: the newest copies and the original end up on top. */
            for (int i = plan.size() - 1; i >= 1; i--)
            {
                CopyInstance instance = plan.get(i);

                if (instance.visible() && instance.alpha() > 0.001D)
                {
                    debugCopies += DEBUG ? 1 : 0;
                    drawCopy(context, form, replay, entity, saved, generator, instance, weights, ordered, trails, cx, cy, cz, relative, now, lead, shift, poseShift, propertiesShift, transformShift);
                }
            }
        }
        finally
        {
            if (DEBUG)
            {
                debugDraw += System.nanoTime() - drawStart;
                debugReport();
            }

            saved.restore(entity);
            FilmModifierPlayback.applyProperties(replay, form, now);
            FilmModifierPlayback.apply(form, replay, now);
            form.modifierPlayback.setReplayAngleOffsets(originalOffsets);
            /* The copies start from the stepped time, which can be behind now by a step: the bake has to reach back that much more */
            CopyAdapters.armBake(form, now, CopyNesting.window(levels) + StepTimeline.leadLag(ordered, generator.modifier(), ModifierKeyframeContext.FILM_REPLAY, maps, now));
            CopyAdapters.armPoseResultSide(form, generator, ordered);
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

        StepTimeline.ProceduralSplit split = FilmModifierPlayback.proceduralSplit(replay, form, FormUtilsClient.getBones(form), now);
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
        Replay replay,
        IEntity entity,
        EntityState present,
        CopyGenerator generator,
        CopyInstance instance,
        Map<String, Float> weights,
        List<Modifier> ordered,
        List<CopyGenerator> trails,
        double cx,
        double cy,
        double cz,
        boolean relative,
        float now,
        float lead,
        float shift,
        float poseShift,
        float propertiesShift,
        float transformShift
    )
    {
        debugLast = DEBUG ? System.nanoTime() : 0L;

        InstanceDrawState state = CopyRenderer.stateOf(
            generator, instance, ordered, trails, ModifierKeyframeContext.FILM_REPLAY, replay.modifierKeyframes, now
        );
        /* The place of the copy is read at its time; its pose, properties and animation at the pose time (the present for a copy that keeps only its position) */
        float time = (float) instance.time();
        float poseT = (float) instance.poseTime(lead);
        int whole = (int) Math.floor(poseT);

        Map<Modifier, Float> ticks = CopyTiming.modifierTicks(ordered, trails, instance, now, ModifierKeyframeContext.FILM_REPLAY, replay.modifierKeyframes);

        lap(0);

        /* Plain time: the copies are generated at the stepped now, each at its own lag, and hold until the body steps */
        replay.properties.applyProperties(form, poseT, 1F, (channel, pose, at) -> at + (StepTimeline.isTransformChannel(channel) ? transformShift : propertiesShift));
        lap(1);
        FilmModifierPlayback.apply(form, replay, poseT, ticks, instance.context());
        lap(2);
        /* The wall clock of a glint is put back to the moment of the copy */
        FilmModifierPlayback.setRealTick(form, now);
        CopyAdapters.setModifierTicks(form, ticks, instance.context());
        CopyAdapters.setResultSide(form, generator, ordered);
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

        if (instance.frozen() && instance.getAnchor().followsPosition())
        {
            /* Frozen pose, but it travels with the form (and turns with it for follow rotation). */
            present.follow(entity, instance.getAnchor().followsRotation(), context.transition);
        }

        lap(3);

        double x = entity.getX() + state.translateX();
        double y = entity.getY() + state.translateY();
        double z = entity.getZ() + state.translateZ();
        BlockPos pos = BlockPos.ofFloored(x, y + 0.5D, z);
        int sky = entity.getWorld().getLightLevel(LightType.SKY, pos);
        int torch = entity.getWorld().getLightLevel(LightType.BLOCK, pos);
        int light = LightmapTextureManager.pack(torch, sky);
        int overlay = OverlayTexture.packUv(OverlayTexture.getU(0F), OverlayTexture.getV(entity.getHurtTimer() > 0));
        Matrix4f target = BaseFilmController.getMatrixForRenderWithRotation(
            entity, cx - state.translateX(), cy - state.translateY(), cz - state.translateZ(), 0F
        );

        if (!relative)
        {
            /* Anchored forms (to a bone of another entity) keep their anchor for the copies too. */
            Pair<Matrix4f, Float> anchored = BaseFilmController.getTotalMatrix(
                context.entities, form.anchor.get(), target, cx, cy, cz, 0F, 0
            );

            if (anchored.a != null)
            {
                Vector3f moved = anchored.a.getTranslation(new Vector3f());
                Vector3f base = target.getTranslation(new Vector3f());

                x += moved.x - base.x;
                y += moved.y - base.y;
                z += moved.z - base.z;
                target = anchored.a;
            }
        }
        lap(4);

        MatrixStack stack = context.stack;
        CopyLimbFilter limbs = CopyLimbFilter.apply(generator, form, ModifierKeyframeContext.FILM_REPLAY, replay.modifierKeyframes, now);

        stack.push();

        if (relative)
        {
            stack.peek().getPositionMatrix().rotate(context.camera.getRotation());
            stack.peek().getNormalMatrix().rotate(context.camera.getRotation());
        }

        MatrixStackUtils.multiply(stack, target);

        CopyRenderer.applyGroupPose(stack, form);
        CopyRenderer.applyLocalTransform(stack, state);

        FormRenderingContext formContext = new FormRenderingContext()
            .set(FormRenderType.ENTITY, entity, stack, light, overlay, poseT - whole)
            .camera(context.camera)
            .animationTick(whole);

        CopyRenderer.configure(formContext, context.color, form, state, CopyAdapters.bakedAt(form, poseT + poseShift, weights, instance.livePose()), weights);
        formContext.mobStates = CopyAdapters.mobStatesAt(form, poseT + poseShift, instance.livePose());
        formContext.stepGroups(copyGroups(form, replay, now, poseT, poseShift));

        lap(5);

        try
        {
            FormUtilsClient.render(form, formContext);
        }
        finally
        {
            limbs.restore();
            lap(6);
        }

        stack.pop();

        if (!relative && state.shadow() && context.shadowRadius > 0F)
        {
            stack.push();
            stack.translate(x - cx, y - cy, z - cz);
            ModelBlockEntityRenderer.renderShadow(
                context.consumers, stack, context.transition, x, y, z, 0F, 0F, 0F, context.shadowRadius, (float) state.alpha()
            );
            stack.pop();
        }
    }

    /** Entity pose to put back after the copies have moved it through the past. */
    private record EntityState(
        double x, double y, double z, double prevX, double prevY, double prevZ,
        float yaw, float pitch, float headYaw, float bodyYaw,
        float prevYaw, float prevPitch, float prevHeadYaw, float prevBodyYaw
    )
    {
        static EntityState capture(IEntity entity)
        {
            return new EntityState(
                entity.getX(), entity.getY(), entity.getZ(), entity.getPrevX(), entity.getPrevY(), entity.getPrevZ(),
                entity.getYaw(), entity.getPitch(), entity.getHeadYaw(), entity.getBodyYaw(),
                entity.getPrevYaw(), entity.getPrevPitch(), entity.getPrevHeadYaw(), entity.getPrevBodyYaw()
            );
        }

        /**
         * Puts the entity where the form is drawn: the interpolation between the previous tick and the current one, like the original
         * (the current tick alone would put a copy that follows the form up to one tick ahead of it).
         *
         * @param transition the partial tick the original is drawn at
         */
        void follow(IEntity entity, boolean rotation, float transition)
        {
            double x = Lerps.lerp(this.prevX, this.x, transition);
            double y = Lerps.lerp(this.prevY, this.y, transition);
            double z = Lerps.lerp(this.prevZ, this.z, transition);

            entity.setPosition(x, y, z);
            entity.setPrevX(x);
            entity.setPrevY(y);
            entity.setPrevZ(z);

            if (rotation)
            {
                float yaw = Lerps.lerp(this.prevYaw, this.yaw, transition);
                float pitch = Lerps.lerp(this.prevPitch, this.pitch, transition);
                float headYaw = Lerps.lerp(this.prevHeadYaw, this.headYaw, transition);
                float bodyYaw = Lerps.lerp(this.prevBodyYaw, this.bodyYaw, transition);

                entity.setYaw(yaw);
                entity.setPitch(pitch);
                entity.setHeadYaw(headYaw);
                entity.setBodyYaw(bodyYaw);
                entity.setPrevYaw(yaw);
                entity.setPrevPitch(pitch);
                entity.setPrevHeadYaw(headYaw);
                entity.setPrevBodyYaw(bodyYaw);
            }
        }

        void restore(IEntity entity)
        {
            entity.setPosition(this.x, this.y, this.z);
            entity.setPrevX(this.prevX);
            entity.setPrevY(this.prevY);
            entity.setPrevZ(this.prevZ);
            entity.setYaw(this.yaw);
            entity.setPitch(this.pitch);
            entity.setHeadYaw(this.headYaw);
            entity.setBodyYaw(this.bodyYaw);
            entity.setPrevYaw(this.prevYaw);
            entity.setPrevPitch(this.prevPitch);
            entity.setPrevHeadYaw(this.prevHeadYaw);
            entity.setPrevBodyYaw(this.prevBodyYaw);
        }
    }
}
