package mchorse.bbs_mod.film.replays.runtime;

import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Result;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Source;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Status;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Trace;
import mchorse.bbs_mod.modifiers.constraint.ConstraintPose;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;
import mchorse.bbs_mod.modifiers.model.Modifier;

import org.joml.Matrix4f;

import java.util.List;

/** Applies the constraints of an actor to the matrix its anchor and its links give, each one from what the one before it left. */
public final class ConstraintResolver
{
    private ConstraintResolver()
    {}

    /** One that cannot be followed does nothing. */
    static Result apply(Source source, List<ConstraintRequest> constraints, Result held, Trace trace)
    {
        Matrix4f view = LinkResolver.getView(source);
        /* In the axes of the world, as what is up is the one of the world */
        Matrix4f matrix = LinkResolver.toWorld(view, held.matrix());
        float shadow = held.shadow();

        for (ConstraintRequest constraint : constraints)
        {
            Result target = getTarget(source, constraint, trace);
            ConstraintPose own = ConstraintPose.of(matrix);
            ConstraintPose goal = target.valid() ? constraint.goal().solve(own, LinkResolver.toWorld(view, target.matrix()), source.path(constraint.actor(), constraint.member())) : null;
            Matrix4f moved = goal == null ? null : own.move(matrix, goal, constraint.influence());

            if (moved != null && moved.isFinite())
            {
                matrix = moved;
                shadow *= constraint.places() ? 1F - constraint.influence() : 1F;
            }
        }

        return new Result(view == null ? matrix : new Matrix4f(view).mul(matrix), shadow, held.status());
    }

    private static Result getTarget(Source source, ConstraintRequest constraint, Trace trace)
    {
        return AnchorResolver.place(source, constraint.actor(), constraint.member(), trace);
    }

    /**
     * Why the target of a constraint cannot be known, or {@link Status#RESOLVED}. A constraint that asks for nothing now (without a target, or
     * turned off) has no answer: {@code null}.
     *
     * @param hold what holds the actor of the constraint
     */
    public static Status check(Source source, ActorHold hold, Modifier constraint)
    {
        for (ConstraintRequest request : hold.constraints())
        {
            if (request.source() == constraint || request.source().instanceId.get().equals(constraint.instanceId.get()))
            {
                return getTarget(source, request, new Trace(hold)).status();
            }
        }

        return null;
    }
}
