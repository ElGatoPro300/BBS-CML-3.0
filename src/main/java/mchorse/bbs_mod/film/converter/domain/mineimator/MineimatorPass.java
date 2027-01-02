package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Matrix4d;
import org.joml.Vector3d;

/**
 * A walk over the objects that places them. One is not enough: what follows, copies or reaches for another object needs that one
 * to be in its place first.
 *
 * @param seconds the time of the frame
 * @param paths whether the objects that follow a path go to it
 * @param pose whether the parts take the pose of the model that theirs hangs from
 * @param copies whether the objects take what they copy from others
 */
record MineimatorPass(double seconds, boolean paths, boolean pose, boolean copies)
{
    /** How much a speed of a unit for each second stretches what has physics. */
    private static final double STRETCH = 0.02D;
    private static final double THINNEST = 0.05D;

    void place(MineimatorNode node)
    {
        MineimatorModifiers modifiers = new MineimatorModifiers(node, this.seconds);
        Vector3d ownPosition = node.vector(MineimatorValue.POS_X);
        Vector3d ownRotation = node.getTurn();
        Vector3d position = new Vector3d(ownPosition).add(modifiers.position);
        Vector3d rotation = new Vector3d(ownRotation).add(modifiers.rotation);
        Matrix4d holder = this.createHolder(node);
        Vector3d stretch = this.spring(node, holder, ownPosition, position).mul(modifiers.scale);

        node.local.set(MineimatorMath.build(position, rotation, node.vector(MineimatorValue.SCA_X).mul(stretch)));

        Vector3d place = holder.transformPosition(position, new Vector3d());
        Matrix4d around = MineimatorMath.removePosition(holder);

        for (MineimatorNode layer : node.layers)
        {
            around.mulLocal(MineimatorMath.rotate(new Matrix4d(), layer.getTurn()));
        }

        Matrix4d matrix = new Matrix4d(around).mul(MineimatorMath.removePosition(node.local)).setTranslation(place);
        boolean turned = node.timeline.inherits("rotation");
        boolean solved = node.isSolved();
        Vector3d bend = new Vector3d(modifiers.bend);

        if (!turned && node.getTarget(MineimatorValue.ROT_TARGET) == null)
        {
            matrix = MineimatorMath.rotate(MineimatorMath.removeRotation(matrix), ownRotation);
        }

        node.unsolved.set(matrix);

        if (solved)
        {
            matrix.mul(node.joint);
        }

        if (this.pose && node.twin != null)
        {
            matrix.mul(node.twin.local);
            bend.add(node.twin.bend);

            if (node.twin.isSolved())
            {
                matrix.mul(node.twin.joint);
            }
        }

        if (node.timeline.scaleResize() || !node.timeline.inherits("scale"))
        {
            matrix = resize(node, around, rotation, stretch, turned, solved).setTranslation(matrix.getTranslation(new Vector3d()));
        }

        if (!node.timeline.inherits("position") && node.getTarget(MineimatorValue.POS_TARGET) == null)
        {
            matrix.setTranslation(ownPosition);
        }

        node.free.set(matrix);

        if (this.copies)
        {
            matrix = MineimatorCopies.apply(node, matrix);
        }

        if (node.timeline.is("camera") && node.is(MineimatorValue.CAM_ROTATE))
        {
            orbit(node, matrix);
        }

        node.matrix.set(matrix);
        MineimatorInheritance.apply(node, bend);
    }

    /**
     * Lets the physics of an object take it away from its place.
     *
     * @param place where its keyframes put it
     * @param position takes where it is
     * @return how much it stretches
     */
    private Vector3d spring(MineimatorNode node, Matrix4d holder, Vector3d place, Vector3d position)
    {
        MineimatorPhysics physics = node.getPhysics();
        Vector3d stretch = new Vector3d(1D);

        if (physics == null)
        {
            return stretch;
        }

        Matrix4d back = holder.invert(new Matrix4d());

        position.add(back.transformDirection(physics.update(node, holder.transformPosition(place, new Vector3d()), this.seconds)));
        stretch.add(back.transformDirection(new Vector3d(physics.velocity)).mul(node.vector(MineimatorValue.MODIFIER_PHYSICS_STRETCH_X)).mul(STRETCH));

        return stretch.max(new Vector3d(THINNEST));
    }

    /** What the place of an object is measured from. */
    private Matrix4d createHolder(MineimatorNode node)
    {
        Matrix4d holder = new Matrix4d();
        MineimatorNode parent = node.parent;
        MineimatorNode followed = this.paths ? node.getTarget(MineimatorValue.PATH_OBJ) : null;

        if (parent != null)
        {
            holder.set(node.timeline.inherits("rot_point") ? parent.getDrawn() : parent.matrix);

            if (parent.bends() && node.timeline.lockBend())
            {
                holder.mul(parent.createBend(parent.bend));
            }
        }

        if (followed != null && followed.path != null)
        {
            holder.mulLocal(followed.path.getPlaceMatrix(node.get(MineimatorValue.PATH_OFFSET))).mulLocal(followed.matrix);
        }

        return holder.mul(node.rest);
    }

    /** The turn with the scales of its parents along its own axes, so a stretched parent does not skew it. */
    private static Matrix4d resize(MineimatorNode node, Matrix4d around, Vector3d rotation, Vector3d stretch, boolean turned, boolean solved)
    {
        Vector3d scale = node.vector(MineimatorValue.SCA_X).mul(stretch);

        for (MineimatorNode at = node; at.parent != null && at.timeline.inherits("scale"); at = at.parent)
        {
            scale.mul(at.parent.vector(MineimatorValue.SCA_X));
        }

        Matrix4d matrix = MineimatorMath.rotate(turned ? MineimatorMath.removeScale(around) : new Matrix4d(), rotation);

        if (solved)
        {
            matrix.mul(node.joint);
        }

        return matrix.scale(scale);
    }

    /** A camera that turns around its place. */
    private static void orbit(MineimatorNode node, Matrix4d matrix)
    {
        double distance = node.get(MineimatorValue.CAM_ROTATE_DISTANCE);
        double around = Math.toRadians(node.get(MineimatorValue.CAM_ROTATE_ANGLE_XY) + 90D);
        double up = Math.toRadians(node.get(MineimatorValue.CAM_ROTATE_ANGLE_Z));

        matrix.translateLocal(distance * Math.cos(around) * Math.cos(up), -distance * Math.sin(around) * Math.cos(up), distance * Math.sin(up));
    }
}
