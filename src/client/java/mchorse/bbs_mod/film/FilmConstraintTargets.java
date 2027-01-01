package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.film.replays.runtime.ConstraintResolver;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.renderers.constraint.OwnConstraintTargets;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.constraint.ConstraintFrame;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.constraint.ConstraintNode;
import mchorse.bbs_mod.modifiers.constraint.ConstraintPose;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTable;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTarget;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTarget.Status;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTargets;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraint;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraints;

import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.ToIntFunction;

/**
 * Finds the targets that the constraints of the body parts and the bones of an actor have in other actors of the film, and leaves them on its form
 * measured from the actor itself.
 */
public final class FilmConstraintTargets
{
    private static final float SINGULAR = 1.0E-12F;

    private FilmConstraintTargets()
    {}

    /**
     * Sets the ones of the moment the form is armed for.
     *
     * @param actor where the actor is in the axes of the source, with its groups
     */
    public static void set(Form form, AnchorResolver.Source source, Matrix4f actor)
    {
        ConstraintTargets targets = form.modifierPlayback.getConstraintTargets();
        Map<ConstraintTargets.Key, ConstraintTarget> found = new HashMap<>();
        ConstraintFrame world = null;
        ToIntFunction<String> actors = LimbConstraints.hasAny(form) ? ConstraintTable.actors(form) : null;

        if (actors != null && actor != null && Math.abs(actor.determinant()) > SINGULAR)
        {
            Replay owner = form.modifierPlayback.getReplay();
            int index = ((Replays) owner.getParent()).getList().indexOf(owner);
            Matrix4f inverse = new Matrix4f(actor).invert();

            world = ConstraintFrame.of(ConstraintPose.of(actor)).toLocal(ConstraintResolver.getWorld(source));

            for (ConstraintNode node : ConstraintNode.of(form, LiveModifierClock.now()))
            {
                if (!node.constraint().isOwn())
                {
                    found.put(node.key(), find(form, source, node, actors.applyAsInt(node.constraint().uid()), index, inverse));
                }
            }
        }

        targets.setActors(new ConstraintTargets.Actors(Map.copyOf(found), world));
    }

    private static ConstraintTarget find(Form form, AnchorResolver.Source source, ConstraintNode node, int target, int owner, Matrix4f inverse)
    {
        LimbConstraint constraint = node.constraint();

        Status problem = OwnConstraintTargets.getProblem(node);

        if (problem != null)
        {
            return ConstraintTarget.failure(problem);
        }

        if (isCarried(form, source, target, owner, node.top(OwnConstraintTargets::getParentBone), new HashSet<>()))
        {
            return ConstraintTarget.failure(Status.CYCLE);
        }

        AnchorResolver.Result place = AnchorResolver.place(source, target, constraint.member());

        return switch (place.status())
        {
            case RESOLVED, UNATTACHED ->
            {
                PathForm path = source.path(target, constraint.member());

                yield path == null && node.needsPath() ? ConstraintTarget.failure(Status.NO_PATH) : ConstraintTarget.found(
                    new Matrix4f(inverse).mul(place.matrix()), path, node.read(() -> ConstraintResolver.read(source, target, constraint.member()))
                );
            }
            case MISSING_ACTOR -> ConstraintTarget.failure(Status.MISSING);
            case MISSING_ATTACHMENT -> ConstraintTarget.failure(node.needsPath() ? Status.NO_PATH : Status.NO_MEMBER);
            case CYCLE, SINGULAR -> ConstraintTarget.failure(Status.CYCLE);
        };
    }

    /** Whether an actor is held, itself or through others, by what a constraint of the owner moves. */
    private static boolean isCarried(Form form, AnchorResolver.Source source, int actor, int owner, String moved, Set<Integer> seen)
    {
        AnchorResolver.Node node = actor == owner || !seen.add(actor) ? null : source.node(actor);

        if (node == null)
        {
            return false;
        }

        Anchor anchor = node.hold().anchor();

        if (isHeldBy(form, source, anchor.replay, anchor.attachment, owner, moved, seen)
            || anchor.previous != null && isHeldBy(form, source, anchor.previous.replay, anchor.previous.attachment, owner, moved, seen))
        {
            return true;
        }

        for (ConstraintRequest request : node.hold().constraints())
        {
            if (isHeldBy(form, source, request.actor(), request.member(), owner, moved, seen))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean isHeldBy(Form form, AnchorResolver.Source source, int actor, String member, int owner, String moved, Set<Integer> seen)
    {
        if (actor == owner)
        {
            return ConstraintMember.getCarriers(form, member, OwnConstraintTargets::getParentBone).contains(moved);
        }

        return isCarried(form, source, actor, owner, moved, seen);
    }

    /** The other actors that have to be in their place before the ones of this one can be known: what holds it, and the targets themselves. */
    static void forEachNeeded(Form form, IntConsumer actors)
    {
        ActorHold hold = form.getHold();

        actors.accept(hold.anchor().replay);

        if (hold.anchor().previous != null)
        {
            actors.accept(hold.anchor().previous.replay);
        }

        if (hold.links() != null)
        {
            for (ActorLink link : List.of(hold.links().turn(), hold.links().place(), hold.links().look(), hold.links().size()))
            {
                actors.accept(link.actor);

                if (link.previous != null)
                {
                    actors.accept(link.previous.actor);
                }
            }
        }

        hold.constraints().forEach((request) -> actors.accept(request.actor()));

        ToIntFunction<String> finder = LimbConstraints.hasAny(form) ? ConstraintTable.actors(form) : null;

        if (finder != null)
        {
            for (ConstraintNode node : ConstraintNode.of(form, LiveModifierClock.now()))
            {
                if (!node.constraint().isOwn())
                {
                    actors.accept(finder.applyAsInt(node.constraint().uid()));
                }
            }
        }
    }
}
