package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.ModifierStackWalk;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * What the constraints of a replay ask for in the frame its form is armed for, in the order of the list. They have a walk of their own, and
 * not a place among the capabilities of the modifiers, because what they do is needed before the form is drawn: where an actor is held is
 * also asked for by the camera, its shadow, the first person and whatever draws it at another time. Zero-UI.
 */
public final class ConstraintTable
{
    private final ToIntFunction<String> actors;
    private final List<ConstraintRequest> requests = new ArrayList<>();

    private ConstraintTable(ToIntFunction<String> actors)
    {
        this.actors = actors;
    }

    /** The constraints on a whole replay, from the form it wears; empty outside a film, as their targets are other replays. */
    public static List<ConstraintRequest> of(Form form)
    {
        Replay owner = form.modifierPlayback.getReplay();

        return owner != null && owner.getParent() instanceof Replays replays ? collect(form, (uid) -> find(replays.getList(), owner, uid)) : List.of();
    }

    /** @param actors the place in the film of the replay with an uid, or {@link ConstraintRequest#NO_ACTOR} */
    public static List<ConstraintRequest> collect(Form form, ToIntFunction<String> actors)
    {
        ModifierPlaybackFrame frame = form.modifierPlayback;

        /* Asked for every actor several times in each frame: one without constraints pays only for looking at its lists */
        if (!has(form, frame.getContextModifiers()))
        {
            return List.of();
        }

        ConstraintTable table = new ConstraintTable(actors);

        ModifierStackWalk.walk(
            form, frame.getContext(), frame.getMaps(), frame.getTick(), frame.getContextModifiers(),
            (modifier) -> modifier instanceof IConstraintModifier,
            (modifier, place, env) -> ((IConstraintModifier) modifier).contributeConstraint(table, env)
        );

        return table.requests.isEmpty() ? List.of() : List.copyOf(table.requests);
    }

    /** Whether a form has constraints, on or off. */
    public static boolean has(Form form, ModifierStack context)
    {
        return ModifiersFeatures.areConstraintsEnabled() && (has(form.modifiers) || has(context));
    }

    private static boolean has(ModifierStack stack)
    {
        if (stack == null)
        {
            return false;
        }

        for (Modifier modifier : stack.getAllTyped())
        {
            if (modifier instanceof IConstraintModifier)
            {
                return true;
            }
        }

        return false;
    }

    /** @param uid the replay of the target. Without one the constraint does nothing, so it is not in the table */
    public void contribute(Modifier source, String uid, String member, float influence, boolean places, ConstraintGoal goal)
    {
        if (!uid.isEmpty() && influence > 0F)
        {
            this.requests.add(new ConstraintRequest(source, this.actors.applyAsInt(uid), member, influence, places, goal));
        }
    }

    /** A replay cannot be its own target: it would carry itself. */
    private static int find(List<Replay> replays, Replay owner, String uid)
    {
        for (int i = 0; i < replays.size(); i++)
        {
            Replay replay = replays.get(i);

            if (uid.equals(replay.uid.get()))
            {
                return replay == owner ? ConstraintRequest.NO_ACTOR : i;
            }
        }

        return ConstraintRequest.NO_ACTOR;
    }
}
