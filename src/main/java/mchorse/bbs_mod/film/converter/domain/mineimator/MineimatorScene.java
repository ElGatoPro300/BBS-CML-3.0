package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.models.mineimator.MineimatorAxes;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;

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
    private final MineimatorSolver solver;
    /** What the sky is when no object changes it. */
    private final Map<MineimatorValue, Object> sky;
    /** The objects that change the sky: the first one that is shown is the one that does. */
    private final List<MineimatorNode> skies = new ArrayList<>();

    /**
     * @param rigs the model of each template that has parts, by the id of the template
     * @param pivots where the geometry of each template starts from its place, by the id of the template
     */
    public MineimatorScene(MineimatorProject project, Map<String, MineimatorRig> rigs, Map<String, Vector3d> pivots)
    {
        this.project = project;
        this.sky = MineimatorProjectReader.readSky(project.background());
        /* An object without a template asks for null, which not every map takes */
        rigs = new HashMap<>(rigs);
        pivots = new HashMap<>(pivots);

        for (MineimatorTimeline timeline : project.timelines())
        {
            MineimatorRig rig = timeline.template() == null ? null : rigs.get(timeline.template());
            MineimatorRig.Part part = rig == null || !timeline.is("bodypart") ? null : rig.parts().get(timeline.part());
            Vector3d pivot = timeline.pivot() == null ? pivots.getOrDefault(timeline.template(), new Vector3d()) : timeline.pivot();

            this.nodes.put(timeline.id(), new MineimatorNode(timeline, this.nodes, part, timeline.partOf() != null && timeline.pivot() == null ? new Vector3d() : pivot));
        }

        for (MineimatorTimeline timeline : project.timelines())
        {
            this.target(this.nodes.get(timeline.id()));
            this.link(this.nodes.get(timeline.id()), rigs.get(timeline.template()));
        }

        for (MineimatorTimeline timeline : project.timelines())
        {
            if (timeline.is("background") && !timeline.hidden())
            {
                this.skies.add(this.nodes.get(timeline.id()));
            }
        }

        for (MineimatorNode node : this.nodes.values())
        {
            node.twin = this.getTwin(node);
        }

        this.sort();
        this.solver = new MineimatorSolver(this.order, project.tempo());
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

    /** The part a model takes the pose of a part from: the one with its name in the model it hangs from. */
    private MineimatorNode getTwin(MineimatorNode node)
    {
        MineimatorNode other = node.owner == null || !node.owner.timeline.inherits("pose") ? null : node.owner.parent;

        if (other == null)
        {
            return null;
        }

        for (MineimatorTimeline timeline : this.project.timelines())
        {
            if (other.timeline.id().equals(timeline.partOf()) && timeline.part().equals(node.timeline.part()))
            {
                return this.nodes.get(timeline.id());
            }
        }

        return null;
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

    /** The object that changes the sky at some frame, or {@code null}. */
    public MineimatorNode getSkyNode()
    {
        return this.skies.isEmpty() ? null : this.skies.get(0);
    }

    /** A number or a color of the sky at the frame it is at. */
    public double getSky(MineimatorValue value)
    {
        for (MineimatorNode node : this.skies)
        {
            if (node.isVisible())
            {
                return node.get(value);
            }
        }

        return (Double) this.sky.getOrDefault(value, value.fallback);
    }

    /** @param loudness how loud its sounds are: without it, no visualizer moves anything */
    public void setLoudness(MineimatorLoudness loudness)
    {
        for (MineimatorNode node : this.order)
        {
            node.loudness = loudness;
        }
    }

    /** Puts everything where it is at a frame. */
    public void update(double frame)
    {
        for (MineimatorNode node : this.order)
        {
            node.track.evaluate(frame);
        }

        this.solver.update(frame);
    }
}
