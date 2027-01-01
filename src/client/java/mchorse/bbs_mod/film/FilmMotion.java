package mchorse.bbs_mod.film;

import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTarget;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTargets;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.motion.ActorPlace;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.modifiers.motion.MotionFrame;
import mchorse.bbs_mod.modifiers.motion.MotionScene;
import mchorse.bbs_mod.modifiers.trail.CopyMotion;
import mchorse.bbs_mod.modifiers.trail.TrailAxis;
import mchorse.bbs_mod.modifiers.trail.TrailFilmAxes;
import mchorse.bbs_mod.utils.Pair;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The motion of an actor of a film. While the film goes on, its past is what was drawn. When it is not known (a jump of the playhead, the first frames, an
 * edit) it is worked out: the film is evaluated at the few moments that are needed, on the form that is drawn, and put back.
 *
 * <p>What cannot be worked out is left still: the physics, and the motion of another actor this one is anchored to.</p>
 */
final class FilmMotion
{
    private final FilmControllerContext context;
    private final Form form;
    private final double cx;
    private final double cy;
    private final double cz;
    private final boolean relative;
    private final float groupTick;
    private final float now;
    private final float window;
    /** Whether what is drawn follows the motion, also in the copies; if not, it is only looked at to know how far the limbs went. */
    private final boolean shapes;
    private final ActorPlace place;
    /** The moments of the copies that are drawn, with the past each one has. */
    private final TreeMap<Double, MotionScene> copies = new TreeMap<>();
    private MotionScene scene;
    private boolean found;

    /**
     * Before anything of the actor is drawn: finds out whether its motion is needed.
     *
     * @param target    where the actor is drawn, from the camera (or the origin of the relative mode)
     * @param groupTick the time its groups are read at
     * @return {@code null} when nothing asks for it, or the draw is not the one of the actor (the picking, an onion skin)
     */
    static FilmMotion prepare(FilmControllerContext context, Form form, Matrix4f target, double cx, double cy, double cz, boolean relative, float groupTick)
    {
        float tick = Float.isNaN(context.animationTick) ? context.stepTick : context.animationTick;

        if (context.replay == null || context.map != null || context.ghost || Float.isNaN(tick))
        {
            return null;
        }

        float window = MotionBakes.window(form);

        if (window < 0F)
        {
            MotionBakes.forget(form);

            return null;
        }

        return new FilmMotion(context, form, target, cx, cy, cz, relative, groupTick, tick + context.transition, window);
    }

    private FilmMotion(
        FilmControllerContext context, Form form, Matrix4f target, double cx, double cy, double cz, boolean relative, float groupTick, float now, float window
    )
    {
        this.context = context;
        this.form = form;
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
        this.relative = relative;
        this.groupTick = groupTick;
        this.now = now;
        this.window = window;
        this.shapes = MotionBakes.drawnWindow(form) >= 0F;
        this.place = this.place(target, groupTick);
        this.scene = new MotionScene(
            now, 0D, false, true, ModifierKeyframeContext.FILM_REPLAY, context.replay.modifierKeyframes, context.replay.contextModifiers
        );
    }

    /** The draw of the actor itself comes next (its copies are drawn before it); it is closed with {@link MotionBakes#end}. */
    void begin()
    {
        if (!this.found)
        {
            this.find(List.of(), 0F);
        }

        MotionBakes.begin(this.form, this.scene, this.place, this.window);
    }

    /**
     * The draw of a copy comes next; it is closed with {@link MotionBakes#end}.
     *
     * @param time one of the moments given to {@link #find}, or one between them: a copy that comes closer than it was thought, once it is known how far its limbs went
     */
    void beginCopy(double time, MotionScene.Copy copy)
    {
        Map.Entry<Double, MotionScene> known = this.copies.floorEntry(time);

        /* What is known of the past of an older one goes for this one too */
        MotionBakes.beginCopy(this.form, (known == null ? this.scene : known.getValue().at(time)).of(copy));
    }

    private ActorPlace place(Matrix4f target, float groupTick)
    {
        Matrix4f matrix = this.group(target, groupTick);
        Vector3d position = new Vector3d(this.cx + matrix.m30(), this.cy + matrix.m31(), this.cz + matrix.m32());

        return new ActorPlace(position, new Matrix4f(matrix).setTranslation(0F, 0F, 0F));
    }

    /** Where the groups of the actor leave it. */
    private Matrix4f group(Matrix4f target, float groupTick)
    {
        MatrixStack stack = new MatrixStack();

        stack.peek().getPositionMatrix().set(target);
        GroupApplication.applyTransforms(stack, this.context.replay, groupTick);

        return stack.peek().getPositionMatrix();
    }

    /**
     * Works out what is not known of the past of the actor and of its copies, all at once: what was worked out is kept while the film stays where it is.
     * It evaluates the film on the form, so it goes before any copy is set up.
     *
     * @param times  the moments the copies show
     * @param travel how far back {@link #travel} is going to look, in ticks
     */
    void find(Collection<Double> times, float travel)
    {
        this.found = true;

        MotionBakes.edited(this.form, TrailFilmAxes.revision(this.context.replay), this.now);

        /* With a direction by hand nobody looks back */
        if (Math.max(this.window, travel) > 0F)
        {
            this.passTicks();
        }

        TreeSet<Double> missing = new TreeSet<>();
        MotionScene scene = this.scene;

        this.scene = this.find(scene, missing, this.window, Math.max(this.window, travel));

        for (double time : this.shapes ? times : List.<Double>of())
        {
            this.copies.computeIfAbsent(time, (key) -> this.find(scene.at(key), missing, this.window));
        }

        if (missing.isEmpty())
        {
            return;
        }

        /* The present tells whether they can be trusted */
        missing.add((double) this.now);

        Collection<Double> unknown = MotionBakes.missing(this.form, missing, this.now, this.isAnchored());

        if (!unknown.isEmpty())
        {
            this.evaluate(unknown);
        }

        if (!MotionBakes.agrees(this.form, this.now, this.place))
        {
            this.scene = this.scene.withPast(0D, false);
            this.copies.replaceAll((time, copy) -> copy.withPast(0D, false));
        }
    }

    /** The other actor is read where it is now, so what is worked out with it is not good for another moment. */
    private boolean isAnchored()
    {
        return this.form.anchor.get().replay != Anchor.NO_ATTACHMENT || this.form.anchor.get().previous != null || !this.form.getHold().constraints().isEmpty()
            || this.form.modifierPlayback.getConstraintTargets().isBound();
    }

    /** While the film goes on, the ticks between the last frame and this one are worked out and go with what was drawn: once in a tick. */
    private void passTicks()
    {
        List<Double> ticks = this.isAnchored() ? List.of() : MotionBakes.passed(this.form, this.now);

        if (!ticks.isEmpty())
        {
            List<Double> moments = new ArrayList<>(ticks);

            /* The present tells whether they can be trusted */
            moments.add((double) this.now);
            this.evaluate(moments);
            MotionBakes.join(this.form, ticks, this.now, this.place);
        }
    }

    /** @return the scene with the past it has; the moments that have to be worked out for it are added to the missing ones */
    private MotionScene find(MotionScene scene, Collection<Double> missing, float... windows)
    {
        Collection<Double> moments = MotionBakes.moments(this.form, scene, windows);

        if (MotionBakes.reaches(this.form, moments.iterator().next(), this.now))
        {
            return scene;
        }

        missing.addAll(moments);

        return scene.withPast(0D, true);
    }

    /** How far some bones went, once {@link #find} was told how far back it is asked for. */
    TrailAxis travel(float window, Map<Form, Set<String>> bones, MotionFrame frame, double cutDistance)
    {
        return MotionBakes.travel(this.form, this.scene, window, bones, frame, cutDistance, 0D);
    }

    /** How its limbs move, the same way. */
    CopyMotion moves()
    {
        return MotionBakes.moves(this.form, this.scene, 0D);
    }

    private void evaluate(Collection<Double> moments)
    {
        long start = ModifierProfiler.start();
        Replay replay = this.context.replay;
        IEntity entity = this.context.entity;
        FilmEntityState saved = FilmEntityState.capture(entity);
        EntityAngleOffsets offsets = this.form.modifierPlayback.getReplayAngleOffsets();
        ConstraintTargets targets = this.form.modifierPlayback.getConstraintTargets();
        Map<ConstraintTargets.Key, ConstraintTarget> present = targets.getActors();
        /* The animations go back from where they are now by as much as what they show does */
        float drawn = Float.isNaN(this.context.heldTransition) ? this.context.transition : this.context.heldTransition;
        float shown = FilmModifierPlayback.poseTime(replay, this.form, this.now);

        try
        {
            for (double moment : moments)
            {
                this.evaluate(moment, drawn - (shown - FilmModifierPlayback.poseTime(replay, this.form, (float) moment)));
            }
        }
        finally
        {
            saved.restore(entity);
            FilmModifierPlayback.applyProperties(replay, this.form, this.now);
            FilmModifierPlayback.apply(this.form, replay, this.now);
            this.form.modifierPlayback.setReplayAngleOffsets(offsets);
            targets.setActors(present);
            ModifierProfiler.end(ModifierProfiler.Section.MOTION_EVALUATED, start);
        }
    }

    /** @param moment kept as it is: it is asked for again, and a film that is long enough rounds it to another one */
    private void evaluate(double moment, float transition)
    {
        float time = (float) moment;
        Replay replay = this.context.replay;
        IEntity entity = this.context.entity;
        ReplayKeyframes.ChannelTime drawn = drawnTime(FilmModifierPlayback.movementTime(replay, this.form), time);
        Set<String> bound = FilmModifierPlayback.entityTransformTracks(replay);

        FilmModifierPlayback.applyProperties(replay, this.form, time);
        FilmModifierPlayback.apply(this.form, replay, time);
        /* An actor is drawn on its way to the tick of the film, so one tick behind it; the tracks a modifier is bound to are not (see CopyFilmRenderer) */
        FilmModifierPlayback.applyEntityTransformOverlays(entity, replay, time - 1F, null, drawn);

        if (!bound.isEmpty())
        {
            FilmModifierPlayback.applyEntityTransformOverlays(entity, replay, time, bound);
        }

        Matrix4f target = FilmEntityRenderer.getMatrixForRenderWithRotation(entity, this.cx, this.cy, this.cz, 0F);

        if (!this.relative)
        {
            FilmAnchorResolver source = new FilmAnchorResolver(this.context.entities, this.cx, this.cy, this.cz, this.context.transition).at(replay, time);
            Pair<Matrix4f, Float> anchored = FilmEntityRenderer.getTotalMatrix(source, this.form.getHold(), target);

            target = anchored.a == null ? target : anchored.a;
            FilmConstraintTargets.set(this.form, source, this.group(target, this.groupTick - (this.now - time)));
        }

        FormRenderer<?> renderer = FormUtilsClient.getRenderer(this.form);

        if (renderer != null)
        {
            MotionBakes.evaluate(this.form, moment, this.place(target, this.groupTick - (this.now - time)));
            renderer.evaluateMotion(entity, moment, transition, new Matrix4f());
        }
    }

    /** The channels a Step Interpolation holds are read at the tick of the film, as the update of the actor does; the rest where they are asked for. */
    private static ReplayKeyframes.ChannelTime drawnTime(ReplayKeyframes.ChannelTime movement, float time)
    {
        return new ReplayKeyframes.ChannelTime()
        {
            @Override
            public float of(String channelId, float tick)
            {
                return this.steps(channelId, tick) ? movement.of(channelId, (float) Math.floor(time)) : tick;
            }

            @Override
            public boolean steps(String channelId, float tick)
            {
                return movement.steps(channelId, time);
            }
        };
    }
}
