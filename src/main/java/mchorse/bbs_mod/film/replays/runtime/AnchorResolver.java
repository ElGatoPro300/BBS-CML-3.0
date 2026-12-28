package mchorse.bbs_mod.film.replays.runtime;

import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.HashSet;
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

        /** Where something that is so far along the path of a replay goes, from the attachment with that name, or null when it is not a path. */
        default Matrix4f curve(int replay, String path, float progress)
        {
            return null;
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
        Set<Integer> path = new HashSet<>();
        if (owner != Anchor.NO_ATTACHMENT)
        {
            path.add(owner);
        }
        return resolve(source, hold, fallback, path);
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

    private static Result resolve(Source source, ActorHold hold, Matrix4f fallback, Set<Integer> path)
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

    private static Result endpoint(Source source, Anchor anchor, float progress, Matrix4f fallback, Set<Integer> path)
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
        if (!path.add(anchor.replay))
        {
            return failure(fallback, Status.CYCLE);
        }
        try
        {
            Node node = source.node(anchor.replay);
            if (node == null)
            {
                return failure(fallback, Status.MISSING_ACTOR);
            }
            Result parent = resolve(source, node.hold, node.matrix, path);
            if (!parent.valid())
            {
                return failure(fallback, parent.status);
            }
            Matrix4f attachment = source.attachment(anchor.replay, anchor.attachment);
            if (attachment == null && !anchor.attachment.isEmpty())
            {
                return failure(fallback, Status.MISSING_ATTACHMENT);
            }
            Matrix4f matrix = new Matrix4f(parent.matrix);
            Matrix4f group = source.groupTransform(anchor.replay);
            if (group != null)
            {
                matrix.mul(group);
            }
            if (attachment != null)
            {
                matrix.mul(attachment);
            }
            Matrix4f curve = source.curve(anchor.replay, anchor.attachment, progress);
            if (curve != null)
            {
                matrix.mul(curve);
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
            path.remove(anchor.replay);
        }
    }

    private static Result failure(Matrix4f fallback, Status status)
    {
        return new Result(new Matrix4f(fallback), 1F, status);
    }
}
