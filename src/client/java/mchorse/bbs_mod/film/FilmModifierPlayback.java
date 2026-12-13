package mchorse.bbs_mod.film;

import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureLayers;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.modifiers.step.StepProperties;
import mchorse.bbs_mod.modifiers.step.StepTimeline;
import mchorse.bbs_mod.modifiers.trail.CopyAdapters;
import mchorse.bbs_mod.settings.values.core.ValueLink;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * FILM_REPLAY entry: arms the form's {@link Form#modifierPlayback} for this
 * frame. Context-only modifiers are evaluated from
 * {@link Replay#contextModifiers} (source) — they are never written onto the
 * entity form copy. Form-owned slots are still synced so the entity copy
 * matches {@code replay.form}.
 *
 * <p>Each properties pass should {@link #clearTree(Form)} all tracked forms
 * before re-arming active replays so skipped/paused entities leave no stale
 * {@code FILM_REPLAY} frame.
 *
 * <p>{@link #apply} walks nested body-part forms (4k-d) with the same maps /
 * tick / context stack as the root (evaluate-from-source).
 */
public final class FilmModifierPlayback
{
    private FilmModifierPlayback()
    {
    }

    /** Says which tick the original is at on {@code form} and every nested body-part form: the frames are the ones of a Trail copy. */
    public static void setRealTick(Form form, float realTick)
    {
        if (form == null)
        {
            return;
        }

        form.modifierPlayback.setRealTick(realTick);

        for (BodyPart part : form.parts.getAllTyped())
        {
            setRealTick(part.getForm(), realTick);
        }
    }

    /**
     * Clears {@link Form#modifierPlayback} on {@code form} and every nested
     * body-part form. Safe for {@code null}.
     */
    public static void clearTree(Form form)
    {
        if (form == null)
        {
            return;
        }

        form.modifierPlayback.clear();

        for (ValueLink.Layer layer : ValueLink.Layer.values())
        {
            OverlayTextureLayers.clearOwn(form, layer);
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            clearTree(part.getForm());
        }
    }

    /**
     * Arms {@code form} and every nested body-part form for this film frame.
     */
    public static void apply(Form form, Replay replay, float tick)
    {
        apply(form, replay, tick, null, null);
    }

    /**
     * Applies the properties and the poses of a replay to a form in a film. When a Step Interpolation modifier covers the pose,
     * the properties or a single property, each channel is read at the stepped time of the stack (section 13 of the Step blueprint);
     * without a Step it is the plain {@code replay.properties.applyProperties}.
     */
    public static void applyProperties(Replay replay, Form form, float tick)
    {
        Form source = replay.form.get() != null ? replay.form.get() : form;

        StepProperties.apply(replay.properties, form, source, stepStack(replay, form), ModifierKeyframeContext.FILM_REPLAY, replay.modifierKeyframes, tick, 1F);

        /* The groups the replay is in come after its own tracks */
        GroupApplication.applyOverrides(replay, form, tick);
    }

    /** The time each movement channel of the entity of a replay is read at: stepped by the Step modifiers that cover it. */
    public static ReplayKeyframes.ChannelTime movementTime(Replay replay, Form form)
    {
        List<Modifier> stack = stepStack(replay, form);

        if (!StepTimeline.hasStep(stack))
        {
            return ReplayKeyframes.ChannelTime.NONE;
        }

        ModifierKeyframeMaps maps = replay.modifierKeyframes;

        return new ReplayKeyframes.ChannelTime()
        {
            @Override
            public float of(String channelId, float tick)
            {
                return StepTimeline.channelTime(stack, null, ModifierKeyframeContext.FILM_REPLAY, maps, channelId, tick);
            }

            @Override
            public boolean steps(String channelId, float tick)
            {
                return StepTimeline.channelCovered(stack, ModifierKeyframeContext.FILM_REPLAY, maps, channelId, tick);
            }
        };
    }

    /** The time the procedural animation of the form is shown at: stepped by the Procedural group of the Steps of the replay. */
    public static float poseTime(Replay replay, Form form, float tick)
    {
        List<Modifier> stack = stepStack(replay, form);

        if (!StepTimeline.hasStep(stack))
        {
            return tick;
        }

        return StepTimeline.proceduralTime(stack, null, ModifierKeyframeContext.FILM_REPLAY, replay.modifierKeyframes, "", null, tick);
    }

    /**
     * The time the procedural animation of the whole form is shown at, and the bones the Procedural group of the Steps of the replay shows at another
     * one (the Limb scope of a Step), grouped by that time.
     */
    public static StepTimeline.ProceduralSplit proceduralSplit(Replay replay, Form form, Collection<String> bones, float tick)
    {
        List<Modifier> stack = stepStack(replay, form);

        if (!StepTimeline.hasStep(stack))
        {
            return new StepTimeline.ProceduralSplit(tick, Map.of());
        }

        return StepTimeline.proceduralSplit(stack, ModifierKeyframeContext.FILM_REPLAY, replay.modifierKeyframes, bones, tick);
    }

    /** How many ticks the animated textures are behind the clock at a tick: the Textures group steps their frame. */
    public static int textureShift(Replay replay, Form form, float tick)
    {
        List<Modifier> stack = stepStack(replay, form);

        if (!StepTimeline.hasStep(stack) || !StepTimeline.texturesCovered(stack, ModifierKeyframeContext.FILM_REPLAY, replay.modifierKeyframes, tick))
        {
            return 0;
        }

        return (int) (Math.floor(StepTimeline.textureTime(stack, ModifierKeyframeContext.FILM_REPLAY, replay.modifierKeyframes, tick)) - Math.floor(tick));
    }

    /** The time the Transform group of the Steps of the replay shows at a tick. */
    public static float transformTime(Replay replay, Form form, float tick)
    {
        List<Modifier> stack = stepStack(replay, form);

        if (!StepTimeline.hasStep(stack))
        {
            return tick;
        }

        return StepTimeline.transformTime(stack, ModifierKeyframeContext.FILM_REPLAY, replay.modifierKeyframes, null, tick);
    }

    /** The time the Properties group of the Steps of the replay shows at a tick. */
    public static float propertiesTime(Replay replay, Form form, float tick)
    {
        List<Modifier> stack = stepStack(replay, form);

        if (!StepTimeline.hasStep(stack))
        {
            return tick;
        }

        return StepTimeline.propertyTime(stack, null, ModifierKeyframeContext.FILM_REPLAY, replay.modifierKeyframes, false, "", null, null, tick);
    }

    /** The modifiers of the replay in the order they run: the ones of the form it plays and the ones of the replay itself. */
    private static List<Modifier> stepStack(Replay replay, Form form)
    {
        Form source = replay.form.get() != null ? replay.form.get() : form;

        return source == null ? List.of() : ModifierEvaluationOrder.merge(source.modifiers, replay.contextModifiers);
    }

    /**
     * Same as above for a Trail copy: the per-modifier ticks and the instance of the copy are armed
     * on the whole tree <em>before</em> the Replay overlays run, so the modifiers after the Trail
     * read the current tick and the rules of the copy reach them.
     */
    public static void apply(Form form, Replay replay, float tick, Map<Modifier, Float> ticks, InstanceContext instance)
    {
        if (form == null || replay == null)
        {
            return;
        }

        armTree(form, replay.form.get(), replay, tick);

        if (ticks != null || instance != null)
        {
            CopyAdapters.setModifierTicks(form, ticks, instance);
        }

        /* Once, at the root: nested forms are walked by the overlay itself. */
        ModifierReplayOverlay.applyPropertyOverlays(
            form,
            ModifierKeyframeContext.FILM_REPLAY,
            replay.modifierKeyframes,
            tick,
            replay.contextModifiers
        );
    }

    /**
     * After {@code ReplayKeyframes.apply}, overlay Replay-scope Shake bindings
     * that target player channels ({@code bodyYaw}, {@code x}, …) onto the entity.
     */
    public static void applyEntityChannels(IEntity entity, Replay replay, float tick)
    {
        if (entity == null || replay == null)
        {
            return;
        }

        ModifierStack formModifiers = resolveFormModifiers(entity, replay);

        ModifierReplayOverlay.applyEntityChannelOverlays(
            entity,
            ModifierKeyframeContext.FILM_REPLAY,
            replay.modifierKeyframes,
            tick,
            formModifiers,
            replay.contextModifiers
        );
    }

    /**
     * Overlay a single interpolated player-channel float (render paths that set
     * LivingEntity angles from keyframes without going through {@link IEntity}).
     */
    public static float overlayEntityChannel(String trackId, float base, Replay replay, float tick)
    {
        return overlayEntityChannel(trackId, base, replay, tick, null, null);
    }

    public static float overlayEntityChannel(String trackId, float base, Replay replay, float tick, Map<Modifier, Float> ticks, ModifierStack formModifiers)
    {
        return overlayEntityChannel(trackId, base, replay, tick, ticks, formModifiers, InstanceContext.ROOT);
    }

    /**
     * @param ticks         the tick of each modifier of a Trail copy ({@code null}: all at {@code tick})
     * @param formModifiers the stack the ticks are keyed by (the entity form's); {@code null}: the source form's
     * @param instance      the instance of the Trail copy the Variables rules are evaluated for (the root for the original)
     */
    public static float overlayEntityChannel(String trackId, float base, Replay replay, float tick, Map<Modifier, Float> ticks, ModifierStack formModifiers, InstanceContext instance)
    {
        if (replay == null)
        {
            return base;
        }

        Form source = replay.form.get();

        if (formModifiers == null)
        {
            formModifiers = source == null ? null : source.modifiers;
        }

        return ModifierReplayOverlay.overlayNumericTrack(
            trackId,
            base,
            ModifierKeyframeContext.FILM_REPLAY,
            replay.modifierKeyframes,
            tick,
            formModifiers,
            replay.contextModifiers,
            ticks,
            instance
        );
    }

    /**
     * Absolute player-transform write at a (possibly fractional) tick — same
     * sampling cadence as Form/Limb overlays in {@link #apply}.
     *
     * <p>When {@code tick} is already {@code floorTick + partialTick} (render
     * path), prev and current are set to the <em>same</em> sample so the later
     * entity render lerp does not apply partial-tick a second time (that double
     * blend reads as choppy, especially at low Shake amounts).
     */
    public static void applyEntityTransformOverlays(IEntity entity, Replay replay, float tick)
    {
        applyEntityTransformOverlays(entity, replay, tick, null);
    }

    /** Whether any of the tracks is an angle of the entity. */
    public static boolean touchesAngles(Set<String> tracks)
    {
        return tracks.contains("yaw") || tracks.contains("pitch") || tracks.contains("headYaw") || tracks.contains("bodyYaw");
    }

    /** The transform tracks of the entity a Replay modifier of this replay is bound to (see {@link ModifierReplayOverlay#entityTransformTracks}). */
    public static Set<String> entityTransformTracks(Replay replay)
    {
        Form source = replay == null ? null : replay.form.get();

        return replay == null ? Set.of() : ModifierReplayOverlay.entityTransformTracks(source == null ? null : source.modifiers, replay.contextModifiers);
    }

    /**
     * @param only the tracks to write ({@code null}: all of them, as a Trail copy needs). A track not in the set is left alone, so the
     *             walking animation, which reads the movement of the entity, and the player who controls an actor keep working
     */
    public static void applyEntityTransformOverlays(IEntity entity, Replay replay, float tick, Set<String> only)
    {
        if (entity == null || replay == null)
        {
            return;
        }

        if (only != null && only.isEmpty())
        {
            Form idle = entity.getForm();

            if (idle != null)
            {
                idle.modifierPlayback.setReplayAngleOffsets(EntityAngleOffsets.NONE);
            }

            return;
        }

        /* A Trail copy: the modifiers after the Trail read the current tick, so every copy gets the same offset. */
        Form entityForm = entity.getForm();
        Map<Modifier, Float> ticks = entityForm == null ? null : entityForm.modifierPlayback.getModifierTicks();
        ModifierStack stack = ticks == null ? null : entityForm.modifiers;
        /* ... and the Variables rules see the copy: its index and count, and the present time */
        InstanceContext instance = entityForm == null ? InstanceContext.ROOT : entityForm.modifierPlayback.getInstance();

        /* The rules and the stack are prepared once for the seven channels below, not once per channel */
        Form sourceForm = replay.form.get();
        ModifierReplayOverlay.TrackBatch batch = ModifierReplayOverlay.batch(
            ModifierKeyframeContext.FILM_REPLAY, replay.modifierKeyframes, tick,
            stack != null ? stack : (sourceForm == null ? null : sourceForm.modifiers), replay.contextModifiers, ticks, instance
        );

        /* A Trail copy reads the keys at the stepped time of each channel (the body is drawn at it), so it is never ahead of the body */
        ReplayKeyframes.ChannelTime time = ReplayKeyframes.ChannelTime.NONE;
        float keyedBodyYaw = replay.keyframes.bodyYaw.interpolate(time.of("bodyYaw", tick)).floatValue();
        float keyedHeadYaw = replay.keyframes.headYaw.interpolate(time.of("headYaw", tick)).floatValue();
        float keyedPitch = replay.keyframes.pitch.interpolate(time.of("pitch", tick)).floatValue();
        float bodyYaw = batch.overlay("bodyYaw", keyedBodyYaw);
        float headYaw = batch.overlay("headYaw", keyedHeadYaw);
        float pitch = batch.overlay("pitch", keyedPitch);

        if (entityForm != null)
        {
            /* What the modifiers added to the angles that turn the head: a bake records it for the original, a copy corrects the head of its baked pose by the difference. */
            entityForm.modifierPlayback.setReplayAngleOffsets(new EntityAngleOffsets(bodyYaw - keyedBodyYaw, headYaw - keyedHeadYaw, pitch - keyedPitch));
        }

        if (only == null || only.contains("x") || only.contains("y") || only.contains("z"))
        {
            double x = batch.overlay("x", replay.keyframes.x.interpolate(time.of("x", tick)).floatValue());
            double y = batch.overlay("y", replay.keyframes.y.interpolate(time.of("y", tick)).floatValue());
            double z = batch.overlay("z", replay.keyframes.z.interpolate(time.of("z", tick)).floatValue());

            entity.setPosition(x, y, z);
            entity.setPrevX(x);
            entity.setPrevY(y);
            entity.setPrevZ(z);
        }

        if (only == null || only.contains("yaw"))
        {
            float yaw = batch.overlay("yaw", replay.keyframes.yaw.interpolate(time.of("yaw", tick)).floatValue());

            entity.setYaw(yaw);
            entity.setPrevYaw(yaw);
        }

        if (only == null || only.contains("pitch"))
        {
            entity.setPitch(pitch);
            entity.setPrevPitch(pitch);
        }

        if (only == null || only.contains("headYaw"))
        {
            entity.setHeadYaw(headYaw);
            entity.setPrevHeadYaw(headYaw);
        }

        if (only == null || only.contains("bodyYaw"))
        {
            entity.setBodyYaw(bodyYaw);
            entity.setPrevBodyYaw(bodyYaw);
        }
    }

    private static ModifierStack resolveFormModifiers(IEntity entity, Replay replay)
    {
        Form source = replay.form.get();

        if (source != null)
        {
            return source.modifiers;
        }

        Form form = entity.getForm();

        return form == null ? null : form.modifiers;
    }

    private static void armTree(Form target, Form source, Replay replay, float tick)
    {
        if (target == null)
        {
            return;
        }

        if (source != null && source != target)
        {
            syncFormModifiers(target, source);
        }

        target.modifierPlayback.set(
            ModifierKeyframeContext.FILM_REPLAY,
            replay.modifierKeyframes,
            tick,
            replay.contextModifiers
        );
        target.modifierPlayback.setReplay(replay);

        for (BodyPart part : target.parts.getAllTyped())
        {
            Form nestedTarget = part.getForm();

            if (nestedTarget == null)
            {
                continue;
            }

            armTree(nestedTarget, findNestedSource(source, part.getUid()), replay, tick);
        }
    }

    /**
     * Resolves the parallel nested form on {@code source} by the body part's
     * persistent id, so removing or moving other parts cannot mismatch them.
     */
    private static Form findNestedSource(Form source, String partUid)
    {
        if (source == null || partUid == null)
        {
            return null;
        }

        BodyPart sourcePart = source.parts.findByUid(partUid);

        return sourcePart == null ? null : sourcePart.getForm();
    }

    private static void syncFormModifiers(Form target, Form source)
    {
        BaseType sourceData = source.modifiers.toData();

        if (Objects.equals(target.modifiers.toData(), sourceData))
        {
            return;
        }

        target.modifiers.fromData(sourceData);
    }
}
