package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.constraint.ConstraintTarget.Status;

import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Where the targets of the constraints of the body parts and the bones of a tree are. They are worked out before the tree is drawn or its matrices
 * are collected, as looking for one poses other forms, and both read them from here: it belongs to the root of the tree. Zero-UI.
 */
public final class ConstraintTargets
{
    /**
     * @param instance the id of the constraint
     * @param moved    what it moves ({@link ConstraintMember#moved})
     */
    public record Key(String instance, String moved)
    {}

    /**
     * What only the film knows.
     *
     * @param targets the ones in other replays
     * @param world   the axes of the world, from the actor
     */
    public record Actors(Map<Key, ConstraintTarget> targets, ConstraintFrame world)
    {
        /** Outside a film the axes of the form are the ones of the world. */
        public static final Actors NONE = new Actors(Map.of(), null);
    }

    private Actors actors = Actors.NONE;
    /** The ones in the same form. */
    private Map<Key, ConstraintTarget> own = Map.of();

    /** The constraint whose offset is being looked for, and what was found. */
    private String keeping;
    private Vector3f kept;

    private long frame = -1L;
    private int generation;
    private float transition;

    /** @return {@code null} when it cannot be followed, or is not known */
    public ConstraintTarget find(LimbConstraint constraint, String moved)
    {
        ConstraintTarget target = (constraint.isOwn() ? this.own : this.actors.targets()).get(new Key(constraint.source().instanceId.get(), moved));

        return target == null || target.status() != Status.FOUND ? null : target;
    }

    /** Whether it is known that a constraint cannot be followed. */
    public boolean isFailed(LimbConstraint constraint, String moved)
    {
        ConstraintTarget target = this.own.get(new Key(constraint.source().instanceId.get(), moved));

        return target != null && target.status() != Status.FOUND;
    }

    /**
     * What all of a constraint would do with something, or {@code null} when it does nothing.
     *
     * @param moved what it moves
     * @param own   where that is
     * @param base  what that hangs from, asked for only when it is needed
     */
    public ConstraintPose solve(LimbConstraint constraint, String moved, ConstraintPose own, Supplier<ConstraintFrame> base)
    {
        ConstraintTarget target = this.find(constraint, moved);
        ConstraintGoal goal = constraint.goal();

        if (target == null || !goal.readsSpace())
        {
            return target == null ? null : goal.solve(own, target.place(), target.path());
        }

        ConstraintFrame world = this.actors.world() == null ? ConstraintFrame.none() : this.actors.world();
        ConstraintSpace space = ConstraintSpace.of(world, base.get(), target.place(), target.reading());

        if (this.kept == null && constraint.source().instanceId.get().equals(this.keeping))
        {
            this.kept = goal.getKept(own, space);
        }

        return goal.solve(own, space);
    }

    /**
     * The offset that leaves what a constraint is on where it is without it, or {@code null} when it does nothing now.
     *
     * @param walk places everything in the tree
     */
    public Vector3f findKept(String instance, Runnable walk)
    {
        this.keeping = instance;
        this.kept = null;

        try
        {
            walk.run();

            return this.kept;
        }
        finally
        {
            this.keeping = null;
            this.kept = null;
        }
    }

    public Actors getActors()
    {
        return this.actors;
    }

    /** What moves the form changes with them, so the ones in the same form are not known any more. */
    public void setActors(Actors actors)
    {
        this.actors = actors;
        this.frame = -1L;
    }

    public void setOwn(Map<Key, ConstraintTarget> own)
    {
        this.own = own.isEmpty() ? Map.of() : new HashMap<>(own);
    }

    /** Whether the ones in the same form are known for a draw. */
    public boolean isKnown(long frame, int generation, float transition)
    {
        return this.frame == frame && this.generation == generation && Float.compare(this.transition, transition) == 0;
    }

    public void setKnown(long frame, int generation, float transition)
    {
        this.frame = frame;
        this.generation = generation;
        this.transition = transition;
    }

    /** Whether it depends on where other actors are. */
    public boolean isBound()
    {
        return !this.actors.targets().isEmpty();
    }

    /** Why a constraint does nothing somewhere, or {@code null} when it does what it has to everywhere it is on. */
    public Status getProblem(String instance)
    {
        Status problem = getProblem(this.actors.targets(), instance);

        return problem == null ? getProblem(this.own, instance) : problem;
    }

    private static Status getProblem(Map<Key, ConstraintTarget> targets, String instance)
    {
        for (Map.Entry<Key, ConstraintTarget> entry : targets.entrySet())
        {
            if (entry.getKey().instance().equals(instance) && entry.getValue().status() != Status.FOUND)
            {
                return entry.getValue().status();
            }
        }

        return null;
    }
}
