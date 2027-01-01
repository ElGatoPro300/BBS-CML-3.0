package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.forms.PartMoves;
import mchorse.bbs_mod.forms.PartPlaces;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.utils.CollectionUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Keeps what a film has of the body parts of an actor with them when its form is edited: its tracks and how they are seen, and what the modifiers, the anchors,
 * the IK and the camera have there. All of it knows a body part by its place among the others.
 */
public final class ReplayParts
{
    private final Replay replay;
    private final PartMoves moves;
    private final ModifierParts modifiers;

    private ReplayParts(Replay replay, Form before)
    {
        this.replay = replay;
        this.moves = new PartMoves(PartPlaces.of(before), PartPlaces.of(replay.form.get()));
        this.modifiers = new ModifierParts(replay.uid.get(), this.moves, before, replay.form.get());
    }

    /**
     * @param edited the form of the replay, or the one of its first person hand, as it is after the edit
     * @param before the same form before it. One that only took the place of another is not an edit
     */
    public static void follow(Film film, Replay replay, ValueForm edited, Form before)
    {
        if (edited == replay.pov.hand.baseForm)
        {
            followHand(replay, new PartMoves(PartPlaces.of(before), PartPlaces.of(edited.get())));

            return;
        }

        ReplayParts parts = new ReplayParts(replay, before);

        if (!parts.moves.isNothing())
        {
            parts.followTracks();
            film.replays.getList().forEach(parts::followModifiers);
            ReplayReferences.follow(film, CollectionUtils.getIndex(film.replays.getList(), replay), parts.moves::follow);
        }
    }

    private static void followHand(Replay replay, PartMoves moves)
    {
        for (FormProperties tracks : List.of(replay.pov.hand.poseTracks, replay.pov.hand.bodyPartTracks))
        {
            tracks.rename(moves.follow(tracks.properties.keySet()));
        }
    }

    private void followTracks()
    {
        this.replay.properties.rename(this.moves.follow(this.replay.properties.properties.keySet()));
        this.followKeys(this.replay.trackTitles.get()).ifPresent(this.replay.trackTitles::set);
        this.followKeys(this.replay.trackColors.get()).ifPresent(this.replay.trackColors::set);

        Map<String, String> shown = this.moves.follow(this.replay.shownHiddenBones.get());

        if (!shown.isEmpty())
        {
            Set<String> bones = new HashSet<>();

            this.replay.shownHiddenBones.get().forEach((id) -> bones.add(shown.getOrDefault(id, id)));
            this.replay.shownHiddenBones.set(bones);
        }

        String axes = this.moves.follow(this.replay.axesPreviewBone.get());

        if (!axes.equals(this.replay.axesPreviewBone.get()))
        {
            this.replay.axesPreviewBone.set(axes);
        }

        /* Without a form of its own the hand is the one of the actor */
        if (this.replay.pov.hand.baseForm.get() == null)
        {
            followHand(this.replay, this.moves);
        }
    }

    private <T> Optional<Map<String, T>> followKeys(Map<String, T> values)
    {
        Map<String, String> ids = this.moves.follow(values.keySet());
        Map<String, T> moved = new HashMap<>();

        values.forEach((id, value) -> moved.put(ids.getOrDefault(id, id), value));

        return ids.isEmpty() ? Optional.empty() : Optional.of(moved);
    }

    private void followModifiers(Replay other)
    {
        List<Runnable> edits = new ArrayList<>();
        List<Runnable> inForm = new ArrayList<>();

        for (Modifier modifier : other.contextModifiers.getAllTyped())
        {
            this.modifiers.followStored(modifier, other == this.replay, edits);
            this.modifiers.followTracks(modifier, other.modifierKeyframes, ModifierKeyframeContext.FILM_REPLAY, other == this.replay, edits);
        }

        this.followForm(other, other.form.get(), other.form.get(), edits, inForm);
        edits.forEach(Runnable::run);

        /* A form does not know which film it is in: the replay tells it */
        if (!inForm.isEmpty())
        {
            BaseValue.edit(other.form, (form) -> inForm.forEach(Runnable::run));
        }
    }

    private void followForm(Replay other, Form root, Form form, List<Runnable> edits, List<Runnable> inForm)
    {
        if (form == null)
        {
            return;
        }

        for (Modifier modifier : form.modifiers.getAllTyped())
        {
            /* What the form has in itself was followed where it was edited */
            this.modifiers.followStored(modifier, false, inForm);
            this.modifiers.followTracks(modifier, other.modifierKeyframes, ModifierKeyframeContext.FILM_REPLAY, other == this.replay, edits);
            this.followStates(root, modifier, inForm);
        }

        for (AnimationState state : form.states.getAllTyped())
        {
            for (Modifier modifier : state.contextModifiers.getAllTyped())
            {
                this.modifiers.followStored(modifier, false, inForm);
                this.modifiers.followTracks(modifier, state.modifierKeyframes, ModifierKeyframeContext.ANIMATION_STATE, false, inForm);
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            this.followForm(other, root, part.getForm(), edits, inForm);
        }
    }

    private void followStates(Form at, Modifier modifier, List<Runnable> edits)
    {
        if (at == null)
        {
            return;
        }

        at.states.getAllTyped().forEach((state) -> this.modifiers.followTracks(modifier, state.modifierKeyframes, ModifierKeyframeContext.ANIMATION_STATE, false, edits));
        at.parts.getAllTyped().forEach((part) -> this.followStates(part.getForm(), modifier, edits));
    }
}
