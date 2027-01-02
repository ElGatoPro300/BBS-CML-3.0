package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Takes the place, the turn or the size of the target. Its numbers are read in a space, mixed with the own ones in another, and put back from it.
 *
 * @param targetLocal whether the target is read as what it is by itself, and not as it is in the scene
 * @param ownLocal    the same for what is constrained
 * @param axes        the ones it takes
 * @param inverted    the ones it takes the other way
 * @param offset      added to the target: blocks, degrees or times
 * @param along    see {@link #getAlong}
 * @param even        whether a size is the same one on the three axes, with the same volume
 */
public record CopyGoal(CopyKind kind, CopyMix mix, boolean targetLocal, boolean ownLocal, CopyAxes axes, CopyAxes inverted, Vector3f offset, boolean even, float along) implements ConstraintGoal
{
    private static final float EPSILON = 1E-6F;

    @Override
    public float getAlong()
    {
        return this.along;
    }

    @Override
    public boolean readsSpace()
    {
        return true;
    }

    /** Where there are no spaces everything is as it is seen. */
    @Override
    public ConstraintPose solve(ConstraintPose own, Matrix4f target, PathForm path)
    {
        return this.solve(own, ConstraintSpace.of(ConstraintFrame.none(), ConstraintFrame.none(), target, null));
    }

    @Override
    public ConstraintPose solve(ConstraintPose own, ConstraintSpace space)
    {
        ConstraintFrame frame = this.ownLocal ? space.base() : space.world();
        ConstraintFrame before = frame.toLocal(own);
        ConstraintFrame target = this.getTarget(space);
        ConstraintPose pose = switch (this.kind)
        {
            case LOCATION -> new ConstraintPose(frame.toPose(new ConstraintFrame(this.getPlace(before.place(), target.place()), before.turn(), before.size())).place(), own.turn(), own.size());
            case ROTATION -> new ConstraintPose(own.place(), frame.toPose(new ConstraintFrame(before.place(), this.getTurn(before.turn(), target.turn()), before.size())).turn(), own.size());
            case SCALE -> new ConstraintPose(own.place(), own.turn(), this.getSize(before.size().absolute(), target.size()).mul(frame.size().absolute(new Vector3f())).mul(ConstraintPose.getSides(own.size())));
        };

        return pose.isFinite() ? pose : null;
    }

    private ConstraintFrame getTarget(ConstraintSpace space)
    {
        return this.targetLocal ? space.local() : space.world().toLocal(space.seen());
    }

    private Vector3d getPlace(Vector3d own, Vector3d target)
    {
        Vector3d place = new Vector3d(own);

        for (int i = 0; i < 3; i++)
        {
            if (this.axes.has(i))
            {
                double value = this.getPlace(target, i) + this.offset.get(i);

                place.setComponent(i, this.mix == CopyMix.ADD ? own.get(i) + value : value);
            }
        }

        return place;
    }

    private double getPlace(Vector3d target, int axis)
    {
        return this.inverted.has(axis) ? -target.get(axis) : target.get(axis);
    }

    private Quaternionf getTurn(Quaternionf own, Quaternionf target)
    {
        Quaternionf turn = this.getInverted(target).mul(getTurn(new Vector3f(this.offset).mul(MathUtils.PI / 180F)));

        if (!this.axes.hasAll() || this.mix == CopyMix.ADD)
        {
            Vector3f angles = getAngles(turn);
            Vector3f mine = getAngles(own);

            for (int i = 0; i < 3; i++)
            {
                float kept = this.mix == CopyMix.REPLACE || this.mix == CopyMix.ADD ? mine.get(i) : 0F;
                float taken = this.mix == CopyMix.ADD ? angles.get(i) + kept : angles.get(i);

                angles.setComponent(i, this.axes.has(i) ? taken : kept);
            }

            turn = getTurn(angles);
        }

        return switch (this.mix)
        {
            case BEFORE -> turn.mul(own);
            case AFTER -> new Quaternionf(own).mul(turn);
            default -> turn;
        };
    }

    private Quaternionf getInverted(Quaternionf target)
    {
        if (!this.inverted.hasAny())
        {
            return new Quaternionf(target);
        }

        Vector3f angles = getAngles(target);

        for (int i = 0; i < 3; i++)
        {
            angles.setComponent(i, this.inverted.has(i) ? -angles.get(i) : angles.get(i));
        }

        return getTurn(angles);
    }

    private static Vector3f getAngles(Quaternionf turn)
    {
        return turn.getEulerAnglesYXZ(new Vector3f());
    }

    private static Quaternionf getTurn(Vector3f angles)
    {
        return new Quaternionf().rotationYXZ(angles.y, angles.x, angles.z);
    }

    private Vector3f getSize(Vector3f own, Vector3f target)
    {
        Vector3f size = new Vector3f(own);
        Vector3f taken = this.getSize(target);

        for (int i = 0; i < 3; i++)
        {
            if (this.axes.has(i))
            {
                float value = taken.get(i) + this.offset.get(i);

                size.setComponent(i, this.mix == CopyMix.MULTIPLY ? own.get(i) * value : value);
            }
        }

        return size;
    }

    /** The size of the target before the offset, without what mirrors it: what copies it stays as it is there. The other way of twice as big is half. */
    private Vector3f getSize(Vector3f target)
    {
        Vector3f size = this.even ? new Vector3f((float) Math.cbrt(Math.abs(target.x * target.y * target.z))) : target.absolute(new Vector3f());

        for (int i = 0; i < 3; i++)
        {
            if (this.inverted.has(i))
            {
                size.setComponent(i, Math.abs(size.get(i)) < EPSILON ? 0F : 1F / size.get(i));
            }
        }

        return size;
    }

    @Override
    public Vector3f getKept(ConstraintPose own, ConstraintSpace space)
    {
        ConstraintFrame before = (this.ownLocal ? space.base() : space.world()).toLocal(own);
        ConstraintFrame target = this.getTarget(space);
        boolean replaces = this.mix == CopyMix.REPLACE;
        Vector3f kept = new Vector3f();

        if (this.kind == CopyKind.ROTATION)
        {
            Quaternionf turn = this.getInverted(target.turn()).conjugate();

            return getAngles(replaces ? turn.mul(before.turn()) : turn).mul(180F / MathUtils.PI);
        }

        Vector3f size = this.getSize(target.size());

        for (int i = 0; i < 3; i++)
        {
            kept.setComponent(i, this.kind == CopyKind.LOCATION
                ? (float) ((replaces ? before.place().get(i) : 0D) - this.getPlace(target.place(), i))
                : (replaces ? Math.abs(before.size().get(i)) : 1F) - size.get(i));
        }

        return kept;
    }
}
