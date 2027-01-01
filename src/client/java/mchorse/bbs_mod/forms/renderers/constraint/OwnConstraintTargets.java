package mchorse.bbs_mod.forms.renderers.constraint;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.constraints.BoneConstraintApplier;
import mchorse.bbs_mod.cubic.ik.SplineIkApplier;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.constraint.ConstraintGraph;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.constraint.ConstraintNode;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTarget;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTarget.Status;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTargets;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraint;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraints;
import mchorse.bbs_mod.modifiers.constraint.LookAtGoal;
import mchorse.bbs_mod.modifiers.constraint.SplineIkGoal;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameCache;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameClock;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds the targets that are in the same tree as their constraints, but for the bones that look at another one of their model. They are asked for before the tree is drawn, or its matrices are collected: it is
 * posed without drawing it, as many times as targets there are that hang from what another constraint moves (one, nearly always).
 */
public final class OwnConstraintTargets
{
    private OwnConstraintTargets()
    {}

    /** @return whether the tree has constraints; nothing else is done for one without them, nor for a form that is not the root */
    public static boolean prepare(FormRenderer<?> renderer, IEntity entity, float transition)
    {
        Form root = renderer.getForm();

        if (ConstraintMember.isBodyPart(root) || !LimbConstraints.hasAny(root))
        {
            return false;
        }

        ConstraintTargets targets = root.modifierPlayback.getConstraintTargets();
        long frame = ModifierFrameClock.frame();
        int generation = root.modifierPlayback.getGeneration();

        if (!ModifierFrameCache.enabled() || !targets.isKnown(frame, generation, transition))
        {
            targets.setKnown(frame, generation, transition);
            find(renderer, root, targets, entity, transition);
        }

        return true;
    }

    private static void find(FormRenderer<?> renderer, Form root, ConstraintTargets targets, IEntity entity, float transition)
    {
        List<ConstraintNode> nodes = ConstraintNode.of(root, LiveModifierClock.now());
        Map<ConstraintTargets.Key, ConstraintTarget> own = new HashMap<>();

        if (nodes.stream().noneMatch((node) -> node.constraint().isOwn()))
        {
            targets.setOwn(own);

            return;
        }

        ConstraintGraph graph = new ConstraintGraph(root, nodes, OwnConstraintTargets::getParentBone);
        List<ConstraintNode> open = new ArrayList<>();

        for (ConstraintNode node : nodes)
        {
            Status problem = node.constraint().isOwn() ? getProblem(root, graph, node) : null;

            if (problem != null)
            {
                own.put(node.key(), ConstraintTarget.failure(problem));
            }
            else if (node.constraint().isOwn() && !isInside(node))
            {
                open.add(node);
            }
        }

        targets.setOwn(own);

        int depth = open.isEmpty() ? 0 : graph.getDepth((node) -> !isInside(node));

        for (int i = 0; i < depth; i++)
        {
            MatrixCache matrices = new MatrixCache().hanging(new Matrix4f());

            renderer.collectMatrices(entity, new MatrixStack(), matrices, "", transition);

            for (ConstraintNode node : open)
            {
                String member = node.constraint().member();
                Matrix4f place = matrices.get(member).attachment();

                own.put(node.key(), place == null ? ConstraintTarget.failure(node.needsPath() ? Status.NO_PATH : Status.NO_MEMBER) : ConstraintTarget.found(
                    node.constraint().goal().reach(place, () -> ConstraintReadings.getTail(root, member)), PathForm.find(root, member), node.read(() -> ConstraintReadings.read(root, matrices, member))
                ));
            }

            targets.setOwn(own);
        }
    }

    private static Status getProblem(Form root, ConstraintGraph graph, ConstraintNode node)
    {
        String member = node.constraint().member();
        Status problem = getProblem(node);

        if (problem != null)
        {
            return problem;
        }

        if (node.needsPath() && PathForm.find(root, member) == null)
        {
            return Status.NO_PATH;
        }

        return ConstraintMember.isInImage(ConstraintMember.findForm(root, member)) ? Status.IMAGE : (graph.isCycle(node) ? Status.CYCLE : null);
    }

    /** Why a constraint can do nothing where it is, whatever its target is, or {@code null}. */
    public static Status getProblem(ConstraintNode node)
    {
        LimbConstraint constraint = node.constraint();

        if (node.problem() != null || !(constraint.goal() instanceof SplineIkGoal goal))
        {
            return node.problem();
        }

        if (constraint.bone().isEmpty())
        {
            return Status.WHOLE;
        }

        ModelInstance model = getModel(node.form());

        return model != null && SplineIkApplier.isTaken(model.model, (ModelForm) node.form(), constraint.bone(), goal.chain()) ? Status.TAKEN : null;
    }

    private static ModelInstance getModel(Form form)
    {
        return FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer ? renderer.getModel() : null;
    }

    /** Whether its target is read where the bones of its model are posed, which needs no pose of the whole tree before. */
    private static boolean isInside(ConstraintNode node)
    {
        ModelInstance model = node.constraint().goal() instanceof LookAtGoal ? getModel(node.form()) : null;

        return model != null && model.model != null && BoneConstraintApplier.isInside(model.model, node.constraint(), FormUtils.getPath(node.form()));
    }

    /** @return the bone a bone of a form hangs from, or {@code null} for none */
    public static String getParentBone(Form form, String bone)
    {
        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);

        if (renderer instanceof MobFormRenderer mob)
        {
            return mob.getParentBone(bone);
        }

        ModelInstance model = renderer instanceof ModelFormRenderer modelRenderer ? modelRenderer.getModel() : null;
        RigBone rig = model == null || model.model == null ? null : model.model.getBone(bone);
        RigBone parent = rig == null ? null : rig.getParentBone();

        return parent == null ? null : parent.getBoneName();
    }
}
