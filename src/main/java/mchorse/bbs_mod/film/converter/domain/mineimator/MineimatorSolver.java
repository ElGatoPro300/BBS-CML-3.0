package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

/** Goes over the objects of a scene as many times as what they take from each other needs, in the order of Mine-imator. */
final class MineimatorSolver
{
    /** A limb may reach for something that hangs from another limb. */
    private static final int REACHES = 2;

    /** Every object after its parent. */
    private final List<MineimatorNode> order;
    private final double tempo;
    private final List<MineimatorNode> limbs = new ArrayList<>();
    private final List<MineimatorNode> paths = new ArrayList<>();
    /** What hangs from a model and takes its pose. */
    private final List<MineimatorNode> posed = new ArrayList<>();
    private double seconds;

    MineimatorSolver(List<MineimatorNode> order, double tempo)
    {
        this.order = order;
        this.tempo = tempo;

        for (MineimatorNode node : order)
        {
            if (MineimatorIk.isLimb(node))
            {
                this.limbs.add(node);
            }

            if (node.timeline.is("path"))
            {
                this.paths.add(node);
            }

            if (node.parent != null && node.timeline.inherits("pose") && (node.parent.timeline.is("char") || node.parent.timeline.is("spblock") || node.parent.timeline.is("model")))
            {
                this.posed.add(node);
            }
        }
    }

    void update(double frame)
    {
        boolean follows = false;

        this.seconds = frame / this.tempo;

        for (MineimatorNode node : this.order)
        {
            node.stale = true;
            node.seconds = this.seconds;
        }

        this.solve(false);

        if (this.paths.isEmpty())
        {
            return;
        }

        for (MineimatorNode path : this.paths)
        {
            this.updatePath(path);
        }

        for (MineimatorNode node : this.order)
        {
            node.stale = node.getTarget(MineimatorValue.PATH_OBJ) != null;
            follows |= node.stale;
        }

        if (follows)
        {
            this.solve(true);
        }
    }

    private void solve(boolean followPaths)
    {
        boolean copies = false;

        for (MineimatorNode node : this.posed)
        {
            node.stale = false;
        }

        this.run(new MineimatorPass(this.seconds, followPaths, false, false));
        this.reach();

        if (!this.posed.isEmpty())
        {
            for (MineimatorNode node : this.posed)
            {
                node.stale = true;
            }

            this.run(new MineimatorPass(this.seconds, false, true, false));
        }

        for (MineimatorNode node : this.order)
        {
            if (MineimatorCopies.has(node))
            {
                copies = true;
                node.stale = true;

                for (MineimatorNode child : node.children)
                {
                    child.stale = true;
                }
            }
        }

        if (copies)
        {
            this.run(new MineimatorPass(this.seconds, false, false, true));
            this.reach();
        }
    }

    /** Places what is stale and what hangs from it. */
    private void run(MineimatorPass pass)
    {
        for (MineimatorNode node : this.order)
        {
            /* An object with layers is placed every time */
            if (!node.stale && node.layers.isEmpty())
            {
                continue;
            }

            node.stale = false;

            if (node.timeline.is("animationlayer") || pass.paths() && (node.timeline.is("path") || node.timeline.is("pathpoint")))
            {
                continue;
            }

            pass.place(node);

            for (MineimatorNode child : node.children)
            {
                child.stale = true;
            }
        }
    }

    private void reach()
    {
        List<MineimatorNode> reaching = new ArrayList<>();

        for (MineimatorNode limb : this.limbs)
        {
            if (limb.getOwnTarget(MineimatorValue.IK_TARGET) != null)
            {
                reaching.add(limb);
            }
        }

        for (int i = 0; i < REACHES && !reaching.isEmpty(); i++)
        {
            for (MineimatorNode limb : reaching)
            {
                MineimatorIk.solve(limb);
                limb.stale = true;
            }

            this.run(new MineimatorPass(this.seconds, false, false, true));
        }
    }

    private void updatePath(MineimatorNode path)
    {
        List<float[]> points = new ArrayList<>();

        for (MineimatorNode node : path.children)
        {
            if (!node.timeline.is("pathpoint"))
            {
                continue;
            }

            Vector3d position = node.vector(MineimatorValue.POS_X);
            MineimatorNode target = node.getOwnTarget(MineimatorValue.POS_TARGET);

            if (target != null)
            {
                copyPosition(path, node, target, position);
            }

            position.add(MineimatorModifiers.shakePoint(node, this.seconds));
            points.add(MineimatorPath.createPoint(position.x, position.y, position.z, node.get(MineimatorValue.PATH_POINT_ANGLE), node.get(MineimatorValue.PATH_POINT_SCALE)));
        }

        path.path = MineimatorPath.create(path.timeline.data(), points.toArray(new float[0][]), path.path);
    }

    /** A point is measured from its path, so what it copies has to be too. */
    private static void copyPosition(MineimatorNode path, MineimatorNode node, MineimatorNode target, Vector3d position)
    {
        Vector3d place = new Vector3d(position).add(node.vector(MineimatorValue.COPY_POS_OFFSET_X));
        Matrix4d holder = new Matrix4d(target.matrix);

        if (!node.is(MineimatorValue.COPY_POS_CHILD))
        {
            /* The path itself loses its turn, as in Mine-imator */
            path.matrix.set(MineimatorMath.removeRotation(path.matrix));
        }
        else if (target.bends() && node.is(MineimatorValue.COPY_POS_BEND))
        {
            holder.mul(target.createBend(target.bend));
        }

        path.matrix.invert(new Matrix4d()).mul(holder).transformPosition(place);
        MineimatorCopies.blendPosition(node, position, place);
    }
}
