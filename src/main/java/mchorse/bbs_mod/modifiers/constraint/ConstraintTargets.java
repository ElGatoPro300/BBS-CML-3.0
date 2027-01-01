package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.constraint.ConstraintTarget.Status;

import java.util.HashMap;
import java.util.Map;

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

    /** The ones in other replays, which only the film knows. */
    private Map<Key, ConstraintTarget> actors = Map.of();
    /** The ones in the same form. */
    private Map<Key, ConstraintTarget> own = Map.of();

    private long frame = -1L;
    private int generation;
    private float transition;

    /** @return {@code null} when it cannot be followed, or is not known */
    public ConstraintTarget find(LimbConstraint constraint, String moved)
    {
        ConstraintTarget target = (constraint.isOwn() ? this.own : this.actors).get(new Key(constraint.source().instanceId.get(), moved));

        return target == null || target.status() != Status.FOUND ? null : target;
    }

    public Map<Key, ConstraintTarget> getActors()
    {
        return this.actors;
    }

    /** What moves the form changes with them, so the ones in the same form are not known any more. */
    public void setActors(Map<Key, ConstraintTarget> actors)
    {
        this.actors = actors.isEmpty() ? Map.of() : Map.copyOf(actors);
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
        return !this.actors.isEmpty();
    }

    /** Why a constraint does nothing somewhere, or {@code null} when it does what it has to everywhere it is on. */
    public Status getProblem(String instance)
    {
        Status problem = getProblem(this.actors, instance);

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
