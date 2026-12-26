package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.models.mineimator.MineimatorAxes;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where everything of a project is at a frame, with the rules of Mine-imator: what an object takes from its parent can be
 * turned off piece by piece. The converter reads the result, so it does not have to know those rules.
 */
public final class MineimatorScene
{
    private final MineimatorProject project;
    private final Map<String, MineimatorNode> nodes = new HashMap<>();
    private final List<MineimatorNode> roots = new ArrayList<>();
    /** Every object after its parent. */
    private final List<MineimatorNode> order = new ArrayList<>();

    /**
     * @param rigs the model of each template that has parts, by the id of the template
     * @param pivots where the geometry of each template starts from its place, by the id of the template
     */
    public MineimatorScene(MineimatorProject project, Map<String, MineimatorRig> rigs, Map<String, Vector3d> pivots)
    {
        this.project = project;
        /* An object without a template asks for null, which not every map takes */
        rigs = new HashMap<>(rigs);
        pivots = new HashMap<>(pivots);

        for (MineimatorTimeline timeline : project.timelines())
        {
            MineimatorRig rig = timeline.template() == null ? null : rigs.get(timeline.template());
            MineimatorRig.Part part = rig == null || !timeline.is("bodypart") ? null : rig.parts().get(timeline.part());
            Vector3d pivot = timeline.pivot() == null ? pivots.getOrDefault(timeline.template(), new Vector3d()) : timeline.pivot();

            this.nodes.put(timeline.id(), new MineimatorNode(timeline, part, timeline.partOf() != null && timeline.pivot() == null ? new Vector3d() : pivot));
        }

        for (MineimatorTimeline timeline : project.timelines())
        {
            this.target(this.nodes.get(timeline.id()));
            this.link(this.nodes.get(timeline.id()), rigs.get(timeline.template()));
        }

        this.sort();
        this.update(0D);
    }

    private void target(MineimatorNode node)
    {
        this.target(node, node.timeline.defaults().values());

        for (MineimatorKeyframe keyframe : node.timeline.keyframes())
        {
            this.target(node, keyframe.values().values());
        }
    }

    private void target(MineimatorNode node, Collection<Object> values)
    {
        for (Object value : values)
        {
            MineimatorNode target = value instanceof String id ? this.nodes.get(id) : null;

            if (target != null && !node.targets.contains(target))
            {
                node.targets.add(target);
            }
        }
    }

    private void link(MineimatorNode node, MineimatorRig rig)
    {
        MineimatorTimeline timeline = node.timeline;

        node.parent = timeline.parent() == null ? null : this.nodes.get(timeline.parent());
        node.owner = timeline.partOf() == null ? null : this.nodes.get(timeline.partOf());

        List<MineimatorNode> siblings = node.parent == null ? this.roots : node.parent.children;

        siblings.add(node);

        if (node.parent != null && timeline.is("animationlayer") && !timeline.hidden())
        {
            node.parent.layers.add(node);
        }

        if (node.part == null || rig == null)
        {
            return;
        }

        MineimatorRig.Part above = rig.parts().get(node.part.parent());

        if (node.owner == null)
        {
            /* A part that is an object of its own is not where it was in the model */
            node.rest = MineimatorMath.removePosition(MineimatorNode.createRest(node.part));

            return;
        }

        node.rest = MineimatorNode.createRest(node.part);

        /* The place of what goes with a bend is measured from the joint, which is where the bend leaves it */
        if (above != null && above.bend() != null && node.part.followsBend())
        {
            Vector3d joint = new Vector3d();

            joint.setComponent(MineimatorAxes.toModel(above.bend().axis), -above.bend().offset);
            node.rest.translateLocal(joint);
        }

        /* Old projects hang every part from the model itself */
        for (; above != null && node.parent == node.owner; above = rig.parts().get(above.parent()))
        {
            node.rest.mulLocal(MineimatorNode.createRest(above));
        }
    }

    private void sort()
    {
        Comparator<MineimatorNode> byTree = Comparator.comparingInt((node) -> node.timeline.order());
        Deque<MineimatorNode> left = new ArrayDeque<>();
        Set<MineimatorNode> seen = new HashSet<>();

        this.roots.sort(byTree);
        left.addAll(this.roots);

        while (!left.isEmpty())
        {
            MineimatorNode node = left.pop();

            if (!seen.add(node))
            {
                continue;
            }

            this.order.add(node);
            node.children.sort(byTree);

            for (int i = node.children.size() - 1; i >= 0; i--)
            {
                left.push(node.children.get(i));
            }
        }
    }

    public MineimatorProject getProject()
    {
        return this.project;
    }

    /** The objects of the first level, in the order of the project. */
    public List<MineimatorNode> getRoots()
    {
        return this.roots;
    }

    /** Every object after its parent. One whose parents go in a circle is not here. */
    public List<MineimatorNode> getNodes()
    {
        return this.order;
    }

    /** The object of an id, or {@code null}. */
    public MineimatorNode get(String id)
    {
        return this.nodes.get(id);
    }

    /** Puts everything where it is at a frame. */
    public void update(double frame)
    {
        for (MineimatorNode node : this.order)
        {
            node.track.evaluate(frame);
        }

        this.pass(frame);
    }

    private void pass(double frame)
    {
        for (MineimatorNode node : this.order)
        {
            if (!node.timeline.is("animationlayer"))
            {
                this.place(node, frame);
                MineimatorInheritance.apply(node);
            }
        }
    }

    private void place(MineimatorNode node, double frame)
    {
        Matrix4d holder = this.createHolder(node);
        Vector3d ownPosition = node.vector(MineimatorValue.POS_X);
        Vector3d ownRotation = node.getTurn();
        Vector3d ownScale = node.vector(MineimatorValue.SCA_X);
        Vector3d position = new Vector3d(ownPosition);
        Vector3d rotation = new Vector3d(ownRotation);

        node.local.set(MineimatorMath.build(position, rotation, ownScale));

        Vector3d place = holder.transformPosition(position, new Vector3d());
        Matrix4d around = MineimatorMath.removePosition(holder);

        for (MineimatorNode layer : node.layers)
        {
            around.mulLocal(MineimatorMath.rotate(new Matrix4d(), layer.getTurn()));
        }

        Matrix4d matrix = new Matrix4d(around).mul(MineimatorMath.removePosition(node.local)).setTranslation(place);
        boolean turned = node.timeline.inherits("rotation");

        if (!turned)
        {
            matrix = MineimatorMath.rotate(MineimatorMath.removeRotation(matrix), ownRotation);
        }

        if (node.timeline.scaleResize() || !node.timeline.inherits("scale"))
        {
            matrix = resize(node, around, rotation, turned).setTranslation(place);
        }

        if (!node.timeline.inherits("position"))
        {
            matrix.setTranslation(ownPosition);
        }

        if (node.timeline.is("camera") && node.is(MineimatorValue.CAM_ROTATE))
        {
            orbit(node, matrix);
        }

        node.matrix.set(matrix);
    }

    /** What the place of an object is measured from. */
    private Matrix4d createHolder(MineimatorNode node)
    {
        Matrix4d holder = new Matrix4d();
        MineimatorNode parent = node.parent;

        if (parent != null)
        {
            holder.set(node.timeline.inherits("rot_point") ? parent.getDrawn() : parent.matrix);

            if (parent.bends() && node.timeline.lockBend())
            {
                holder.mul(parent.createBend(parent.bend));
            }
        }

        return holder.mul(node.rest);
    }

    /** The turn with the scales of its parents along its own axes, so a stretched parent does not skew it. */
    private static Matrix4d resize(MineimatorNode node, Matrix4d around, Vector3d rotation, boolean turned)
    {
        Vector3d scale = node.vector(MineimatorValue.SCA_X);

        for (MineimatorNode at = node; at.parent != null && at.timeline.inherits("scale"); at = at.parent)
        {
            scale.mul(at.parent.vector(MineimatorValue.SCA_X));
        }

        Matrix4d holder = turned ? MineimatorMath.removeScale(around) : new Matrix4d();

        return MineimatorMath.rotate(holder, rotation).scale(scale);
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
