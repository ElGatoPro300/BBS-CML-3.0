package mchorse.bbs_mod.film.replays.runtime;

import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Result;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Source;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Status;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Trace;
import mchorse.bbs_mod.modifiers.constraint.ConstraintFrame;
import mchorse.bbs_mod.modifiers.constraint.ConstraintPose;
import mchorse.bbs_mod.modifiers.constraint.ConstraintReading;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;
import mchorse.bbs_mod.modifiers.constraint.ConstraintSpace;
import mchorse.bbs_mod.modifiers.model.Modifier;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.List;

/** Applies the constraints of an actor to the matrix its anchor gives, each one from what the one before it left. */
public final class ConstraintResolver
{
    private ConstraintResolver()
    {}

    /**
     * One that cannot be followed does nothing.
     *
     * @param fallback where the movement of the actor puts it
     * @param held     where it is without constraints
     */
    static Result apply(Source source, ActorHold hold, Matrix4f fallback, Result held, Trace trace)
    {
        return apply(source, hold, fallback, held, trace, null, null);
    }

    /**
     * The offset that leaves an actor where it is without one of its constraints, or {@code null} when that one does nothing now.
     *
     * @param owner the place of the actor in the film
     */
    public static Vector3f findKept(Source source, ActorHold hold, Matrix4f fallback, int owner, String instance)
    {
        Vector3f kept = new Vector3f(Float.NaN);
        Result held = AnchorResolver.resolve(source, hold.with(List.of()), fallback, owner);

        if (held.valid())
        {
            apply(source, hold, fallback, held, new Trace(hold), instance, kept);
        }

        return kept.isFinite() ? kept : null;
    }

    private static Result apply(Source source, ActorHold hold, Matrix4f fallback, Result held, Trace trace, String keeping, Vector3f kept)
    {
        Matrix4f view = getView(source);
        /* In the axes of the world, as what is up is the one of the world */
        Matrix4f matrix = toWorld(view, held.matrix());
        float shadow = held.shadow();

        for (ConstraintRequest constraint : hold.constraints())
        {
            Result target = reach(source, constraint, getTarget(source, constraint, trace));
            ConstraintPose own = ConstraintPose.of(matrix);
            ConstraintPose goal = null;

            if (target.valid() && constraint.goal().readsSpace())
            {
                ConstraintSpace space = getSpace(source, hold, fallback, constraint, view, target, trace);

                goal = constraint.goal().solve(own, space);

                Vector3f offset = constraint.source().instanceId.get().equals(keeping) ? constraint.goal().getKept(own, space) : null;

                if (offset != null)
                {
                    kept.set(offset);
                }
            }
            else if (target.valid())
            {
                goal = constraint.goal().solve(own, toWorld(view, target.matrix()), source.path(constraint.actor(), constraint.member()));
            }

            Matrix4f moved = goal == null ? null : own.move(matrix, goal, constraint.influence());

            if (moved != null && moved.isFinite())
            {
                matrix = moved;
                shadow *= constraint.places() ? 1F - constraint.influence() : 1F;
            }
        }

        return new Result(view == null ? matrix : new Matrix4f(view).mul(matrix), shadow, held.status());
    }

    private static ConstraintSpace getSpace(Source source, ActorHold hold, Matrix4f fallback, ConstraintRequest constraint, Matrix4f view, Result target, Trace trace)
    {
        ConstraintFrame world = ConstraintFrame.at(source.origin().negate(new Vector3d()));
        Matrix4f base = AnchorResolver.getBase(source, hold, fallback, trace);

        return ConstraintSpace.of(
            world, base == null ? world : ConstraintFrame.of(ConstraintPose.of(toWorld(view, base))),
            toWorld(view, target.matrix()), read(source, constraint.actor(), constraint.member(), trace)
        );
    }

    /** What a target says about itself. What a whole replay is by itself only the film knows. */
    public static ConstraintReading read(Source source, int actor, String member)
    {
        return read(source, actor, member, new Trace());
    }

    private static ConstraintReading read(Source source, int actor, String member, Trace trace)
    {
        ConstraintReading reading = source.reading(actor, member);

        return member.isEmpty() ? new ConstraintReading(reading.front(), AnchorResolver.getLocal(source, actor, trace)) : reading;
    }

    /** The axes of the world in the ones of the source, which the first person turns with the view. */
    public static ConstraintFrame getWorld(Source source)
    {
        Matrix4f view = getView(source);
        Quaternionf turn = view == null ? new Quaternionf() : view.getUnnormalizedRotation(new Quaternionf());

        return new ConstraintFrame(turn.transform(source.origin().negate(new Vector3d())), turn, new Vector3f(1F));
    }

    /** The place of a target that goes along its bone. */
    private static Result reach(Source source, ConstraintRequest constraint, Result target)
    {
        return target.valid()
            ? new Result(constraint.goal().reach(target.matrix(), () -> source.tail(constraint.actor(), constraint.member())), target.shadow(), target.status())
            : target;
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

    /** How the matrices of the source are turned from the world (the first person has them in the view), or null when they are not. */
    private static Matrix4f getView(Source source)
    {
        Matrix4f view = source.worldToRender(new Matrix4f(), source.origin()).setTranslation(0F, 0F, 0F);

        return view.equals(new Matrix4f()) ? null : view;
    }

    private static Matrix4f toWorld(Matrix4f view, Matrix4f matrix)
    {
        return view == null ? new Matrix4f(matrix) : new Matrix4f(view).invert().mul(matrix);
    }
}
