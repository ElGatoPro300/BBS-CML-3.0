package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.cubic.bend.BoneBend;

import org.joml.Matrix4d;
import org.joml.Vector3d;

/** Turns a limb and its bend so its end reaches a target, with the steps Mine-imator takes: another way ends in another pose. */
final class MineimatorIk
{
    private static final int STEPS = 30;
    private static final double REACHED = 0.01D;
    private static final double NUDGE = 0.0001D;

    private MineimatorIk()
    {}

    /** Only what bends on its lower half and only forward or backward. */
    static boolean isLimb(MineimatorNode node)
    {
        if (!node.bends() || node.part.length() <= 0F)
        {
            return false;
        }

        BoneBend bend = node.part.bend();

        return bend.axis == 1 && !bend.positive && bend.isEnabled(0) && !bend.isEnabled(1) && !bend.isEnabled(2);
    }

    static void solve(MineimatorNode node)
    {
        MineimatorNode target = node.getOwnTarget(MineimatorValue.IK_TARGET);

        if (target == null)
        {
            return;
        }

        MineimatorNode side = node.getOwnTarget(MineimatorValue.IK_TARGET_ANGLE);
        boolean inverted = node.part.bend().isInverted(0);
        Vector3d goal = target.getPosition();
        Vector3d pole = side == null ? null : side.getPosition();

        if (pole != null)
        {
            separate(pole, node.getPosition());
            separate(pole, goal);
        }

        Matrix4d joint = new Matrix4d(node.unsolved).mul(node.createBend(new Vector3d()));
        Vector3d[] places = {node.unsolved.getTranslation(new Vector3d()), joint.getTranslation(new Vector3d()), joint.transformPosition(new Vector3d(0D, 0D, -node.part.length()))};

        places[2].lerp(goal, node.track.get(MineimatorValue.IK_BLEND), goal);

        boolean straight = reach(places, goal, inverted);
        Matrix4d inverse = node.unsolved.invert(new Matrix4d());

        for (Vector3d place : places)
        {
            inverse.transformPosition(place);
        }

        if (pole != null)
        {
            inverse.transformPosition(pole);
        }

        write(node, places, pole, straight, inverted);
    }

    private static void separate(Vector3d pole, Vector3d place)
    {
        for (int i = 0; i < 3; i++)
        {
            if (pole.get(i) == place.get(i))
            {
                pole.setComponent(i, pole.get(i) + NUDGE);
            }
        }
    }

    /** Moves the joint and the end. @return whether the target is too far, which leaves the limb straight */
    private static boolean reach(Vector3d[] places, Vector3d goal, boolean inverted)
    {
        double[] lengths = {places[0].distance(places[1]), places[1].distance(places[2])};

        if (!inverted)
        {
            /* It starts from the other side, so the joint bends the way it can */
            places[1].sub(places[0]).negate().add(places[0]);
            places[2].sub(places[0]).negate().add(places[0]);
        }

        if (places[0].distance(goal) > lengths[0] + lengths[1])
        {
            Vector3d direction = getDirection(places[0], goal);

            places[1].set(places[0]).fma(lengths[0], direction);
            places[2].set(places[1]).fma(lengths[1], direction);

            return true;
        }

        Vector3d toGoal = getDirection(places[0], goal);
        Vector3d toJoint = getDirection(places[0], places[1]);

        if (toGoal.absolute(new Vector3d()).equals(toJoint.absolute(new Vector3d())))
        {
            goal.fma(NUDGE, normalize(toGoal.cross(-1D, 0D, 0D, new Vector3d())));
        }

        /* The start never moves, so only a goal on it ends before all the steps */
        for (int i = 0; i < STEPS && places[0].distance(goal) > REACHED; i++)
        {
            Vector3d joint = new Vector3d(goal).fma(lengths[1], getDirection(goal, places[1]));

            places[1].set(places[0]).fma(lengths[0], getDirection(places[0], joint));
            places[2].set(places[1]).fma(lengths[1], getDirection(places[1], goal));
        }

        return false;
    }

    /** @param pole where the joint has to look at, or {@code null}; it and the places are measured from the limb */
    private static void write(MineimatorNode node, Vector3d[] places, Vector3d pole, boolean straight, boolean inverted)
    {
        double offset = Math.toRadians(node.track.get(MineimatorValue.IK_ANGLE_OFFSET));
        Vector3d start = places[0];
        Vector3d whole = getDirection(start, places[2]);

        if (pole != null && !straight)
        {
            Vector3d from = project(places[1], start, whole).sub(start);
            Vector3d to = project(pole, start, whole).sub(start);
            double angle = from.length() * to.length() < NUDGE ? 0D : from.angleSigned(to, whole);

            places[1].sub(start).rotateAxis(angle + offset, whole.x, whole.y, whole.z).add(start);
        }

        Vector3d upper = getDirection(start, places[1]);
        Vector3d lower = getDirection(places[1], places[2]);
        Vector3d front;

        if (pole == null && straight)
        {
            front = getSide(upper);
        }
        else
        {
            front = getDirection(project(straight ? pole : places[2], start, upper), start);

            if (straight)
            {
                front.rotateAxis(offset, whole.x, whole.y, whole.z).negate();
            }

            if (inverted)
            {
                front.negate();
            }
        }

        Vector3d up = upper.negate(new Vector3d());
        Vector3d right = normalize(front.cross(up, new Vector3d()));

        node.joint = new Matrix4d(
            right.x, right.y, right.z, 0D,
            front.x, front.y, front.z, 0D,
            up.x, up.y, up.z, 0D,
            0D, 0D, 0D, 1D
        );
        node.jointBend = Math.toDegrees(Math.acos(Math.max(-1D, Math.min(1D, upper.dot(lower)))));
    }

    /** Some direction across another one. */
    private static Vector3d getSide(Vector3d direction)
    {
        if (direction.x == 0D && direction.y == 0D)
        {
            return new Vector3d(0D, 1D, 0D);
        }

        return normalize(new Vector3d(-direction.x * direction.z, -direction.y * direction.z, direction.x * direction.x + direction.y * direction.y));
    }

    private static Vector3d project(Vector3d place, Vector3d plane, Vector3d normal)
    {
        return new Vector3d(place).fma(normal.dot(plane) - normal.dot(place), normal);
    }

    private static Vector3d getDirection(Vector3d from, Vector3d to)
    {
        Vector3d direction = normalize(to.sub(from, new Vector3d()));

        return direction.lengthSquared() == 0D ? direction.set(0D, 1D, 0D) : direction;
    }

    private static Vector3d normalize(Vector3d vector)
    {
        return vector.lengthSquared() == 0D ? vector : vector.normalize();
    }
}
