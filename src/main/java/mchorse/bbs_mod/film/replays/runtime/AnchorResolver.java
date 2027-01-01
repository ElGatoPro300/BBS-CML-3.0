package mchorse.bbs_mod.film.replays.runtime;

import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.modifiers.constraint.ConstraintFrame;
import mchorse.bbs_mod.modifiers.constraint.ConstraintPose;
import mchorse.bbs_mod.modifiers.constraint.ConstraintReading;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** Evaluates anchor chains and world-preserving offsets without engine or UI state. */
public final class AnchorResolver
{
    public enum Status { RESOLVED, UNATTACHED, MISSING_ACTOR, MISSING_ATTACHMENT, CYCLE, SINGULAR }

    public record Node(Matrix4f matrix, ActorHold hold) {}
    public record Result(Matrix4f matrix, float shadow, Status status)
    {
        public boolean valid()
        {
            return this.status == Status.RESOLVED || this.status == Status.UNATTACHED;
        }
    }
    public interface Source
    {
        Node node(int replay);
        Matrix4f attachment(int replay, String path);

        /** The path of a replay that is at an attachment, with its points as they are now, or null when what is there is not a path. */
        default PathForm path(int replay, String attachment)
        {
            return null;
        }

        /** What the form of a replay says about a bone or a body part of it. */
        default ConstraintReading reading(int replay, String attachment)
        {
            return ConstraintReading.plain();
        }

        /** What the groups of a replay put on it after its own anchor, or null for nothing. */
        default Matrix4f groupTransform(int replay)
        {
            return null;
        }

        /** The point of the world the matrices of this source are relative to. */
        default Vector3d origin()
        {
            return new Vector3d();
        }

        /** The matrix of something that stands at a position of the world; only the rotation and the scale of the basis are used. */
        default Matrix4f worldToRender(Matrix4f basis, Vector3d position)
        {
            return new Matrix4f(basis).setTranslation(new Vector3d(position).sub(this.origin()).get(new Vector3f()));
        }
    }

    /** What is being resolved, to notice what depends on itself. */
    static final class Trace
    {
        /** The actors whose anchors are followed. */
        private final Set<Integer> anchors = new HashSet<>();
        /** The links that are followed. They are told apart by themselves, as an actor does not know its own number. */
        private final Set<ActorLink> links = Collections.newSetFromMap(new IdentityHashMap<>());

        /** The constraints that are followed, told apart by themselves as the links are. */
        private final Set<Modifier> constraints = Collections.newSetFromMap(new IdentityHashMap<>());

        Trace(ActorLinks links)
        {
            this.enter(links);
        }

        Trace(ActorHold hold)
        {
            this.enter(hold.links());
            this.enter(hold.constraints());
        }

        private void enter(List<ConstraintRequest> constraints)
        {
            constraints.forEach((constraint) -> this.constraints.add(constraint.source()));
        }

        private void exit(List<ConstraintRequest> constraints)
        {
            constraints.forEach((constraint) -> this.constraints.remove(constraint.source()));
        }

        private boolean follows(List<ConstraintRequest> constraints)
        {
            return constraints.stream().anyMatch((constraint) -> this.constraints.contains(constraint.source()));
        }

        private boolean enter(ActorLinks links)
        {
            return links == null || (this.links.add(links.turn()) & this.links.add(links.place()) & this.links.add(links.look()) & this.links.add(links.size()));
        }

        private void exit(ActorLinks links)
        {
            this.links.removeAll(List.of(links.turn(), links.place(), links.look(), links.size()));
        }
    }

    private AnchorResolver()
    {}

    public static boolean isActive(Anchor anchor)
    {
        return anchor != null && (anchor.world || anchor.replay != Anchor.NO_ATTACHMENT
            || (anchor.previous != null && (anchor.previous.world || anchor.previous.replay != Anchor.NO_ATTACHMENT)));
    }

    /**
     * The only endpoint a keyframe value stands at, or null when it is between two. An easing that goes under 0 or over 1 is still
     * between them: it is blended past the endpoint.
     */
    public static Anchor settled(Anchor anchor)
    {
        if (anchor.previous == null || anchor.equals(anchor.previous) || anchor.x == 1F)
        {
            return anchor;
        }

        return anchor.x == 0F ? anchor.previous : null;
    }

    public static Result resolve(Source source, ActorHold hold, Matrix4f fallback)
    {
        return resolve(source, hold, fallback, Anchor.NO_ATTACHMENT);
    }

    public static Result resolve(Source source, ActorHold hold, Matrix4f fallback, int owner)
    {
        Trace trace = new Trace((ActorLinks) null);
        if (owner != Anchor.NO_ATTACHMENT)
        {
            trace.anchors.add(owner);
        }
        return resolve(source, hold, fallback, trace, false);
    }

    /** Returns null when a destination cannot be inverted safely. */
    public static Matrix4f rebase(Matrix4f world, Matrix4f destination)
    {
        if (!world.isFinite() || !destination.isFinite() || Math.abs(destination.determinant()) < 1E-8F)
        {
            return null;
        }
        Matrix4f offset = new Matrix4f(destination).invert().mul(world);
        return offset.isFinite() ? offset : null;
    }

    /**
     * @param carried whether something is anchored to it. What an actor looks at, or takes something from, may look back at it: it is
     *                then read without its own links. But what is anchored to it goes wherever they take it, so those links have no answer.
     *                The same goes for the constraints
     */
    private static Result resolve(Source source, ActorHold hold, Matrix4f fallback, Trace trace, boolean carried)
    {
        Result held = linked(source, hold, fallback, trace, carried);

        if (hold.constraints().isEmpty() || !held.valid())
        {
            return held;
        }

        if (trace.follows(hold.constraints()))
        {
            return carried ? failure(fallback, Status.CYCLE) : held;
        }

        trace.enter(hold.constraints());

        try
        {
            return ConstraintResolver.apply(source, hold, fallback, held, trace);
        }
        finally
        {
            trace.exit(hold.constraints());
        }
    }

    private static Result linked(Source source, ActorHold hold, Matrix4f fallback, Trace trace, boolean carried)
    {
        Result held = anchor(source, hold, fallback, trace);

        if (hold.links() == null || !held.valid())
        {
            return held;
        }

        if (trace.links.contains(hold.links().turn()))
        {
            return carried ? failure(fallback, Status.CYCLE) : held;
        }

        trace.enter(hold.links());

        try
        {
            return LinkResolver.apply(source, hold.links(), held, trace);
        }
        finally
        {
            trace.exit(hold.links());
        }
    }

    /** Where what a link takes is, or why it cannot be known. */
    static Result link(Source source, ActorLink link, Trace trace)
    {
        return place(source, link.actor, link.attachment, trace);
    }

    /** Where an actor, or a bone of it, is for something that looks at it without hanging from it. */
    static Result place(Source source, int actor, String attachment, Trace trace)
    {
        return target(source, actor, attachment, new Matrix4f(), trace, false);
    }

    /** Where an actor, or a bone of it, is for something of another actor that is tied to it. */
    public static Result place(Source source, int actor, String attachment)
    {
        return place(source, actor, attachment, new Trace((ActorLinks) null));
    }

    /** What an actor hangs from, in the axes of the source: what its anchor gives before the offset of the actor. It is {@code null} for the world. */
    static Matrix4f getBase(Source source, ActorHold hold, Matrix4f fallback, Trace trace)
    {
        Anchor anchor = hold.anchor().copy();

        if (hold.anchor().previous != null)
        {
            anchor.previous = hold.anchor().previous.copy();
            anchor.previous.offset.identity();
            anchor.x = hold.anchor().x;
        }

        anchor.offset.identity();

        Result base = anchor(source, new ActorHold(anchor, hold.progress()), fallback, trace);

        return base.status == Status.RESOLVED ? base.matrix : null;
    }

    /** What an actor is by itself: from what its anchor gives, and without what its groups do to it. */
    static ConstraintFrame getLocal(Source source, int actor, Trace trace)
    {
        Node node = source.node(actor);
        Result place = node == null ? null : resolve(source, node.hold, node.matrix, trace, false);

        if (place == null || !place.valid())
        {
            return null;
        }

        Matrix4f form = source.attachment(actor, "");
        Matrix4f base = getBase(source, node.hold, node.matrix, trace);
        ConstraintFrame axes = base == null ? ConstraintResolver.getWorld(source) : ConstraintFrame.of(ConstraintPose.of(base));

        return axes.toLocal(ConstraintPose.of(form == null ? place.matrix : new Matrix4f(place.matrix).mul(form)));
    }

    private static Result anchor(Source source, ActorHold hold, Matrix4f fallback, Trace path)
    {
        Anchor anchor = hold.anchor();
        Anchor settled = settled(anchor);
        if (settled != null)
        {
            return endpoint(source, settled, hold.progress(), fallback, path);
        }
        Result from = endpoint(source, anchor.previous, hold.progress(), fallback, path);
        Result to = endpoint(source, anchor, hold.progress(), fallback, path);
        if (!from.valid() || !to.valid())
        {
            return failure(fallback, !from.valid() ? from.status : to.status);
        }
        Matrix4f matrix = Matrices.lerp(from.matrix, to.matrix, anchor.x);
        float shadow = MathUtils.clamp(from.shadow + (to.shadow - from.shadow) * anchor.x, 0F, 1F);
        return matrix.isFinite()
            ? new Result(matrix, shadow, to.status)
            : failure(fallback, Status.SINGULAR);
    }

    private static Result endpoint(Source source, Anchor anchor, float progress, Matrix4f fallback, Trace path)
    {
        if (anchor.world)
        {
            Matrix4f matrix = source.worldToRender(anchor.offset, anchor.position);
            return matrix.isFinite() ? new Result(matrix, 1F, Status.UNATTACHED) : failure(fallback, Status.SINGULAR);
        }
        if (anchor.replay == Anchor.NO_ATTACHMENT)
        {
            Matrix4f matrix = new Matrix4f(fallback).mul(anchor.offset);
            return matrix.isFinite() ? new Result(matrix, 1F, Status.UNATTACHED) : failure(fallback, Status.SINGULAR);
        }
        if (!path.anchors.add(anchor.replay))
        {
            return failure(fallback, Status.CYCLE);
        }
        try
        {
            Result target = target(source, anchor.replay, anchor.attachment, fallback, path, true);
            if (!target.valid())
            {
                return target;
            }
            Matrix4f matrix = target.matrix;
            PathForm curve = source.path(anchor.replay, anchor.attachment);
            if (curve != null)
            {
                matrix.mul(curve.getCurve().getMatrix(progress));
            }
            if (anchor.scale)
            {
                Matrix3f basis = matrix.get3x3(new Matrix3f());
                Vector3f axis = new Vector3f();
                for (int column = 0; column < 3; column++)
                {
                    basis.getColumn(column, axis);
                    if (axis.lengthSquared() < 1E-12F)
                    {
                        return failure(fallback, Status.SINGULAR);
                    }
                    basis.setColumn(column, axis.normalize());
                }
                matrix.set3x3(basis);
            }
            if (anchor.translate)
            {
                Vector3f position = matrix.getTranslation(new Vector3f());
                matrix.set(fallback).setTranslation(position);
            }
            matrix.mul(anchor.offset);
            return matrix.isFinite() ? new Result(matrix, 0F, Status.RESOLVED) : failure(fallback, Status.SINGULAR);
        }
        finally
        {
            path.anchors.remove(anchor.replay);
        }
    }

    /** Where an actor, or a bone of it, is. */
    private static Result target(Source source, int replay, String path, Matrix4f fallback, Trace trace, boolean carried)
    {
        Node node = source.node(replay);
        if (node == null)
        {
            return failure(fallback, Status.MISSING_ACTOR);
        }
        Result parent = resolve(source, node.hold, node.matrix, trace, carried);
        if (!parent.valid())
        {
            return failure(fallback, parent.status);
        }
        Matrix4f attachment = source.attachment(replay, path);
        if (attachment == null && !path.isEmpty())
        {
            return failure(fallback, Status.MISSING_ATTACHMENT);
        }
        Matrix4f matrix = new Matrix4f(parent.matrix);
        Matrix4f group = source.groupTransform(replay);
        if (group != null)
        {
            matrix.mul(group);
        }
        if (attachment != null)
        {
            matrix.mul(attachment);
        }
        return new Result(matrix, 0F, Status.RESOLVED);
    }

    private static Result failure(Matrix4f fallback, Status status)
    {
        return new Result(new Matrix4f(fallback), 1F, status);
    }
}
