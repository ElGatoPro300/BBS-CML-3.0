package mchorse.bbs_mod.film.replays.runtime;

import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Result;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Source;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Status;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver.Trace;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Applies what an actor takes from others to the matrix its anchor gives. A link that cannot be followed does nothing. */
public final class LinkResolver
{
    private static final float EPSILON = 1E-6F;

    /** Where something is, how it is turned and its size, in the axes of the world. */
    private record Pose(Vector3f place, Quaternionf turn, Vector3f size)
    {
        private static Pose of(Matrix4f matrix)
        {
            return new Pose(matrix.getTranslation(new Vector3f()), matrix.getNormalizedRotation(new Quaternionf()), matrix.getScale(new Vector3f()));
        }
    }

    /** What a link asks for, and how much of it. */
    private record Goal(Pose pose, float amount) {}

    private LinkResolver()
    {}

    static Result apply(Source source, ActorLinks links, Result held, Trace trace)
    {
        Matrix4f view = getView(source);
        Matrix4f matrix = toWorld(view, held.matrix());
        float shadow = held.shadow();

        for (ActorLinks.Kind kind : ActorLinks.Kind.values())
        {
            Goal goal = getGoal(source, view, kind, links.get(kind), Pose.of(matrix), trace);

            if (goal != null)
            {
                apply(kind, matrix, goal);

                /* The shadow stays under where the movement of the actor is */
                shadow *= kind == ActorLinks.Kind.PLACE ? 1F - goal.amount : 1F;
            }
        }

        matrix = view == null ? matrix : new Matrix4f(view).mul(matrix);

        return matrix.isFinite() ? new Result(matrix, shadow, held.status()) : held;
    }

    /** Why a link cannot be followed, or {@link Status#RESOLVED}. */
    public static Status check(Source source, ActorHold hold, ActorLink link, int owner)
    {
        return link.actor == owner ? Status.CYCLE : AnchorResolver.link(source, link, new Trace(hold.links())).status();
    }

    /**
     * The difference that leaves the actor as it is without the link, or null when the link cannot be followed.
     *
     * @param hold what holds the actor, with the link among its links
     */
    public static Vector3f keep(Source source, ActorHold hold, Matrix4f fallback, ActorLinks.Kind kind, int owner)
    {
        ActorLink link = hold.links().get(kind).copy();
        ActorLinks before = hold.links();

        /* Only what is applied before it */
        for (ActorLinks.Kind other : ActorLinks.Kind.values())
        {
            before = other.ordinal() < kind.ordinal() ? before : before.with(other, new ActorLink());
        }

        if (link.actor == owner)
        {
            return null;
        }

        Result still = AnchorResolver.resolve(source, new ActorHold(hold.anchor(), hold.progress(), before), fallback, owner);
        Matrix4f view = getView(source);
        Pose own = Pose.of(toWorld(view, still.matrix()));

        link.offset.zero();
        link.x = link.y = link.z = true;

        Pose goal = still.valid() ? getPose(source, view, kind, link, own, new Trace(hold.links())) : null;

        if (goal == null)
        {
            return null;
        }

        Vector3f offset = switch (kind)
        {
            case PLACE -> new Vector3f(own.place).sub(goal.place);
            case SIZE -> new Vector3f(own.size).sub(goal.size);
            case TURN, LOOK -> new Quaternionf(goal.turn).conjugate().mul(own.turn).getEulerAnglesYXZ(new Vector3f()).mul(180F / MathUtils.PI);
        };

        return offset.isFinite() ? offset : null;
    }

    private static void apply(ActorLinks.Kind kind, Matrix4f matrix, Goal goal)
    {
        Pose own = Pose.of(matrix);

        if (kind == ActorLinks.Kind.PLACE)
        {
            matrix.setTranslation(own.place.lerp(goal.pose.place, goal.amount, new Vector3f()));
        }
        else if (kind == ActorLinks.Kind.SIZE)
        {
            Vector3f size = own.size.lerp(goal.pose.size, goal.amount, new Vector3f());

            matrix.scale(ratio(size.x, own.size.x), ratio(size.y, own.size.y), ratio(size.z, own.size.z));
        }
        else
        {
            /* Only the difference is applied, so whatever else the matrix has stays */
            Quaternionf change = own.turn.slerp(goal.pose.turn, goal.amount, new Quaternionf()).mul(new Quaternionf(own.turn).conjugate());

            matrix.set3x3(new Matrix3f().rotation(change).mul(matrix.get3x3(new Matrix3f())));
        }
    }

    private static float ratio(float size, float own)
    {
        return Math.abs(own) < EPSILON ? 1F : size / own;
    }

    /** Between two keyframes, each one gives its own and they are mixed. One that cannot be followed only takes away from how much. */
    private static Goal getGoal(Source source, Matrix4f view, ActorLinks.Kind kind, ActorLink link, Pose own, Trace trace)
    {
        if (!link.isActive())
        {
            return null;
        }

        Pose to = getPose(source, view, kind, link, own, trace);
        float amount = to == null ? 0F : MathUtils.clamp(link.amount, 0F, 1F);

        if (link.previous != null)
        {
            float blend = MathUtils.clamp(link.blend, 0F, 1F);
            Pose from = getPose(source, view, kind, link.previous, own, trace);
            float before = from == null ? 0F : MathUtils.clamp(link.previous.amount, 0F, 1F) * (1F - blend);

            amount *= blend;

            if (before + amount > EPSILON)
            {
                to = from == null ? to : to == null ? from : mix(from, to, amount / (before + amount));
            }

            amount += before;
        }

        return to == null || amount < EPSILON ? null : new Goal(to, amount);
    }

    private static Pose mix(Pose from, Pose to, float amount)
    {
        return new Pose(from.place.lerp(to.place, amount, new Vector3f()), from.turn.slerp(to.turn, amount, new Quaternionf()), from.size.lerp(to.size, amount, new Vector3f()));
    }

    /** What the link asks for: only what its kind changes is not the actor's own, and only in its axes. */
    private static Pose getPose(Source source, Matrix4f view, ActorLinks.Kind kind, ActorLink link, Pose own, Trace trace)
    {
        if (link.actor == ActorLink.NO_ACTOR)
        {
            return null;
        }

        Result result = AnchorResolver.link(source, link, trace);

        if (!result.valid())
        {
            return null;
        }

        Pose target = Pose.of(toWorld(view, result.matrix()));

        return switch (kind)
        {
            case PLACE -> new Pose(pick(link, target.place.add(link.offset, new Vector3f()), own.place), own.turn, own.size);
            case SIZE -> new Pose(own.place, own.turn, pick(link, target.size.add(link.offset, new Vector3f()), own.size));
            case TURN -> new Pose(own.place, turn(link, target.turn, own.turn), own.size);
            case LOOK ->
            {
                Vector3f way = target.place.sub(own.place, new Vector3f());

                yield way.lengthSquared() < EPSILON ? null : new Pose(own.place, turn(link, look(way, own.turn), own.turn), own.size);
            }
        };
    }

    /** The turn whose front goes that way, straight up. */
    private static Quaternionf look(Vector3f way, Quaternionf own)
    {
        float flat = (float) Math.sqrt(way.x * way.x + way.z * way.z);
        float yaw = flat < EPSILON ? own.getEulerAnglesYXZ(new Vector3f()).y : (float) Math.atan2(way.x, way.z);

        return new Quaternionf().rotationYXZ(yaw, (float) -Math.atan2(way.y, flat), 0F);
    }

    private static Quaternionf turn(ActorLink link, Quaternionf target, Quaternionf own)
    {
        Quaternionf turned = new Quaternionf(target).rotateYXZ(MathUtils.toRad(link.offset.y), MathUtils.toRad(link.offset.x), MathUtils.toRad(link.offset.z));

        if (link.x && link.y && link.z)
        {
            return turned;
        }

        Vector3f angles = pick(link, turned.getEulerAnglesYXZ(new Vector3f()), own.getEulerAnglesYXZ(new Vector3f()));

        return new Quaternionf().rotationYXZ(angles.y, angles.x, angles.z);
    }

    private static Vector3f pick(ActorLink link, Vector3f target, Vector3f own)
    {
        return new Vector3f(link.x ? target.x : own.x, link.y ? target.y : own.y, link.z ? target.z : own.z);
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
