package mchorse.bbs_mod.film;

import mchorse.bbs_mod.cubic.EntityAngleOffsets;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.modifiers.trail.TrailCopies;

import java.util.Map;
import java.util.Objects;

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
            TrailCopies.setModifierTicks(form, ticks, instance);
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
        if (entity == null || replay == null)
        {
            return;
        }

        /* A Trail copy: the modifiers after the Trail read the current tick, so every copy gets the same offset. */
        Form entityForm = entity.getForm();
        Map<Modifier, Float> ticks = entityForm == null ? null : entityForm.modifierPlayback.getModifierTicks();
        ModifierStack stack = ticks == null ? null : entityForm.modifiers;
        /* ... and the Variables rules see the copy: its index and count, and the present time */
        InstanceContext instance = entityForm == null ? InstanceContext.ROOT : entityForm.modifierPlayback.getInstance();

        float keyedBodyYaw = replay.keyframes.bodyYaw.interpolate(tick).floatValue();
        float keyedHeadYaw = replay.keyframes.headYaw.interpolate(tick).floatValue();
        float keyedPitch = replay.keyframes.pitch.interpolate(tick).floatValue();
        float bodyYaw = overlayEntityChannel("bodyYaw", keyedBodyYaw, replay, tick, ticks, stack, instance);
        float headYaw = overlayEntityChannel("headYaw", keyedHeadYaw, replay, tick, ticks, stack, instance);
        float pitch = overlayEntityChannel("pitch", keyedPitch, replay, tick, ticks, stack, instance);

        if (entityForm != null)
        {
            /* What the modifiers added to the angles that turn the head: a bake records it for the original, a copy corrects the head of its baked pose by the difference. */
            entityForm.modifierPlayback.setReplayAngleOffsets(new EntityAngleOffsets(bodyYaw - keyedBodyYaw, headYaw - keyedHeadYaw, pitch - keyedPitch));
        }

        double x = overlayEntityChannel("x", replay.keyframes.x.interpolate(tick).floatValue(), replay, tick, ticks, stack, instance);
        double y = overlayEntityChannel("y", replay.keyframes.y.interpolate(tick).floatValue(), replay, tick, ticks, stack, instance);
        double z = overlayEntityChannel("z", replay.keyframes.z.interpolate(tick).floatValue(), replay, tick, ticks, stack, instance);

        entity.setPosition(x, y, z);
        entity.setPrevX(x);
        entity.setPrevY(y);
        entity.setPrevZ(z);

        float yaw = overlayEntityChannel(
            "yaw", replay.keyframes.yaw.interpolate(tick).floatValue(), replay, tick, ticks, stack, instance
        );

        entity.setYaw(yaw);
        entity.setPitch(pitch);
        entity.setHeadYaw(headYaw);
        entity.setBodyYaw(bodyYaw);
        entity.setPrevYaw(yaw);
        entity.setPrevPitch(pitch);
        entity.setPrevHeadYaw(headYaw);
        entity.setPrevBodyYaw(bodyYaw);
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
