package mchorse.bbs_mod.film;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.settings.values.base.BaseValue;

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
        if (form == null || replay == null)
        {
            return;
        }

        applyTree(form, replay.form.get(), replay, tick);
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
        if (replay == null)
        {
            return base;
        }

        Form source = replay.form.get();
        ModifierStack formModifiers = source == null ? null : source.modifiers;

        return ModifierReplayOverlay.overlayNumericTrack(
            trackId,
            base,
            ModifierKeyframeContext.FILM_REPLAY,
            replay.modifierKeyframes,
            tick,
            formModifiers,
            replay.contextModifiers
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

        double x = overlayEntityChannel("x", replay.keyframes.x.interpolate(tick).floatValue(), replay, tick);
        double y = overlayEntityChannel("y", replay.keyframes.y.interpolate(tick).floatValue(), replay, tick);
        double z = overlayEntityChannel("z", replay.keyframes.z.interpolate(tick).floatValue(), replay, tick);

        entity.setPosition(x, y, z);
        entity.setPrevX(x);
        entity.setPrevY(y);
        entity.setPrevZ(z);

        float yaw = overlayEntityChannel(
            "yaw", replay.keyframes.yaw.interpolate(tick).floatValue(), replay, tick
        );
        float pitch = overlayEntityChannel(
            "pitch", replay.keyframes.pitch.interpolate(tick).floatValue(), replay, tick
        );
        float headYaw = overlayEntityChannel(
            "headYaw", replay.keyframes.headYaw.interpolate(tick).floatValue(), replay, tick
        );
        float bodyYaw = overlayEntityChannel(
            "bodyYaw", replay.keyframes.bodyYaw.interpolate(tick).floatValue(), replay, tick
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

    private static void applyTree(Form target, Form source, Replay replay, float tick)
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
        /* Numeric/shape-key Replay overlays after property keyframes this frame. */
        ModifierReplayOverlay.applyPropertyOverlays(
            target,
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

            applyTree(nestedTarget, findNestedSource(source, part.getId()), replay, tick);
        }
    }

    /**
     * Resolves the parallel nested form on {@code source}. BodyPartManager syncs
     * ids to list indices ({@code "0"}, {@code "1"}, …), so {@link
     * mchorse.bbs_mod.settings.values.core.ValueList#get(String)} matches by
     * index string; also falls back to an id equality scan.
     */
    private static Form findNestedSource(Form source, String partId)
    {
        if (source == null || partId == null)
        {
            return null;
        }

        BaseValue raw = source.parts.get(partId);

        if (raw instanceof BodyPart sourcePart)
        {
            return sourcePart.getForm();
        }

        for (BodyPart candidate : source.parts.getAllTyped())
        {
            if (partId.equals(candidate.getId()))
            {
                return candidate.getForm();
            }
        }

        return null;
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
