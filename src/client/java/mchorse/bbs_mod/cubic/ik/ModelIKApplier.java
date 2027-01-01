package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.ik.solver.IKJoint;
import mchorse.bbs_mod.cubic.ik.solver.IKTree;
import mchorse.bbs_mod.cubic.ik.solver.IKTreeSolver;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;
import mchorse.bbs_mod.cubic.render.ModelPivotFrames;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Directs the compiled IK chains onto a model, cubic and BOBJ alike, through
 * the channel-space tree solver or analytic two-bone limb solver.
 */
public final class ModelIKApplier
{
    private static final float EPS = 1.0e-6F;

    private ModelIKApplier()
    {
    }

    private record ResolvedChain(ModelIKCache.CompiledChain chain, List<String> workIds, Vector3f target, Quaternionf tipTarget, boolean pole, Vector3f polePoint, float poleAngle, float softness, float weight)
    {
    }

    private record RestChain(Vector3f root, Vector3f elbow, Vector3f effector, Quaternionf lift)
    {
    }

    public static void apply(IModel model, List<ModelIKCache.CompiledChain> chains, Map<String, JointDoF> jointDoF, Map<String, Vector3f> controllerTargets, Map<String, Vector3f> poleTargets, Map<String, Float> targetWeights, Map<String, Float> poleWeights, Map<String, IKControl> controls, List<SplineIkApplier.Chain> splines)
    {
        if (model == null || chains == null || chains.isEmpty() && splines.isEmpty())
        {
            return;
        }

        List<ModelIKCache.CompiledChain> ordered = new ArrayList<>(chains);
        /* Those go after the chains, see LookApplier */
        ordered.removeIf((chain) -> chain.mode() == IKMode.LOOK);
        ordered.sort(Comparator.comparingInt((ModelIKCache.CompiledChain chain) -> rootDepth(model, chain)));

        /* Of the ones that are as deep, in the order of the list */
        Deque<SplineIkApplier.Chain> curves = new ArrayDeque<>(splines.stream().sorted(Comparator.comparingInt((chain) -> depthOf(model, chain.ids().get(0)))).toList());

        for (List<ModelIKCache.CompiledChain> group : groupOverlapping(ordered))
        {
            while (!curves.isEmpty() && depthOf(model, curves.peek().ids().get(0)) <= rootDepth(model, group.get(0)))
            {
                SplineIkApplier.apply(model, curves.poll());
            }

            Set<String> wanted = new HashSet<>();

            for (ModelIKCache.CompiledChain chain : group)
            {
                wanted.add(chain.target());
                wanted.addAll(chain.chainRootToEffector());
                wanted.addAll(chain.points());

                if (chain.poleTarget() != null && !chain.poleTarget().isEmpty())
                {
                    wanted.add(chain.poleTarget());
                }
            }

            Map<String, PivotFrame> frames = new HashMap<>(wanted.size() * 2);
            ModelPivotFrames.collect(model, wanted, frames, null);

            if (group.size() == 1 && group.get(0).mode() == IKMode.CURVE)
            {
                IKControl control = controls == null ? IKControl.DEFAULT : controls.getOrDefault(group.get(0).tip(), IKControl.DEFAULT);

                ModelIKRuntime.moveTarget(frames, group.get(0).target(), controllerTargets, targetWeights);
                ModelIKRuntime.moveTarget(frames, group.get(0).poleTarget(), poleTargets, poleWeights);

                if (!control.enabled || control.weight <= 0F || CurveChainApplier.apply(model, group.get(0), frames, control))
                {
                    continue;
                }
            }

            if (group.size() == 1 && (group.get(0).bend() || group.get(0).classic()))
            {
                ModelIKCache.CompiledChain chain = group.get(0);
                ResolvedChain r = resolveChain(model, chain, frames, controllerTargets, poleTargets, targetWeights, poleWeights, controls);

                if (r == null)
                {
                    continue;
                }

                if (chain.bend() && BendLimbApplier.apply(model, r.workIds(), frames, r.target(), r.polePoint(), r.pole() ? r.poleAngle() : 0F, r.softness(), r.weight()))
                {
                    continue;
                }

                if (chain.classic() && ClassicLimbSolver.apply(model, r.workIds(), frames, r.target(), r.tipTarget(), r.polePoint(), r.poleAngle(), r.softness(), r.weight(), chain.stretch(), chain.squash()))
                {
                    continue;
                }
            }

            applyGroup(model, group, frames, jointDoF, controllerTargets, poleTargets, targetWeights, poleWeights, controls);
        }

        curves.forEach((chain) -> SplineIkApplier.apply(model, chain));
        StretchBones.carry(model, chains);
    }

    private static List<List<ModelIKCache.CompiledChain>> groupOverlapping(List<ModelIKCache.CompiledChain> ordered)
    {
        List<List<ModelIKCache.CompiledChain>> groups = new ArrayList<>();
        List<Set<String>> groupBones = new ArrayList<>();

        for (ModelIKCache.CompiledChain chain : ordered)
        {
            List<Integer> touching = new ArrayList<>();

            for (int g = 0; g < groups.size(); g++)
            {
                for (String bone : chain.chainRootToEffector())
                {
                    if (groupBones.get(g).contains(bone))
                    {
                        touching.add(g);
                        break;
                    }
                }
            }

            if (touching.isEmpty())
            {
                List<ModelIKCache.CompiledChain> group = new ArrayList<>();
                group.add(chain);
                groups.add(group);
                groupBones.add(new HashSet<>(chain.chainRootToEffector()));
                continue;
            }

            int first = touching.get(0);

            for (int t = touching.size() - 1; t >= 1; t--)
            {
                int g = touching.get(t);
                groups.get(first).addAll(groups.get(g));
                groupBones.get(first).addAll(groupBones.get(g));
                groups.remove(g);
                groupBones.remove(g);
            }

            groups.get(first).add(chain);
            groupBones.get(first).addAll(chain.chainRootToEffector());
        }

        return groups;
    }

    private static int rootDepth(IModel model, ModelIKCache.CompiledChain chain)
    {
        List<String> ids = chain.chainRootToEffector();
        String group = ids.isEmpty() ? chain.tip() : ids.get(0);

        return depthOf(model, group);
    }

    private static int depthOf(IModel model, String bone)
    {
        String group = bone;
        int depth = 0;

        while (group != null && !group.isEmpty() && depth < 256)
        {
            String parent = model.getParentGroupKey(group);

            if (parent == null || parent.equals(group))
            {
                break;
            }

            group = parent;
            depth++;
        }

        return depth;
    }

    private static ResolvedChain resolveChain(IModel model, ModelIKCache.CompiledChain chain, Map<String, PivotFrame> frames, Map<String, Vector3f> controllerTargets, Map<String, Vector3f> poleTargets, Map<String, Float> targetWeights, Map<String, Float> poleWeights, Map<String, IKControl> controls)
    {
        IKControl control = controls == null ? null : controls.get(chain.tip());

        if (control == null)
        {
            control = IKControl.DEFAULT;
        }

        if (!control.enabled)
        {
            return null;
        }

        boolean pole = control.pole;
        float softness = control.softness;
        float weight = control.weight;
        float poleAngle = (float) Math.toRadians(control.poleAngle);

        if (weight <= 0F)
        {
            return null;
        }

        PivotFrame targetFrame = frames.get(chain.target());

        if (targetFrame == null)
        {
            return null;
        }

        List<String> chainIds = chain.chainRootToEffector();
        boolean tipRotation = chain.tipRotation();
        String tailId = tipRotation ? autoTailId(model, chainIds) : null;
        List<String> workIds = tailId == null ? chainIds : chainIds.subList(0, chainIds.size() - 1);

        if (workIds.size() < 2)
        {
            return null;
        }

        Vector3f override = controllerTargets == null ? null : controllerTargets.get(chain.target());
        Vector3f target = new Vector3f(targetFrame.position());

        if (override != null)
        {
            target.lerp(override, weightOf(targetWeights, chain.target()));
        }

        Quaternionf tipTarget = tipRotation && targetFrame.worldRotation() != null ? new Quaternionf(targetFrame.worldRotation()) : null;

        if (tailId != null && tipTarget != null)
        {
            shiftTargetForTail(target, tipTarget, workIds.get(workIds.size() - 1), tailId, frames);
        }

        Vector3f polePoint = resolvePolePoint(pole, chain.poleTarget(), frames, poleTargets, poleWeights);

        return new ResolvedChain(chain, workIds, target, tipTarget, pole, polePoint, poleAngle, softness, weight);
    }

    private static void applyGroup(IModel model, List<ModelIKCache.CompiledChain> group, Map<String, PivotFrame> frames, Map<String, JointDoF> jointDoF, Map<String, Vector3f> controllerTargets, Map<String, Vector3f> poleTargets, Map<String, Float> targetWeights, Map<String, Float> poleWeights, Map<String, IKControl> controls)
    {
        List<ResolvedChain> resolved = new ArrayList<>(group.size());

        for (ModelIKCache.CompiledChain chain : group)
        {
            ResolvedChain r = resolveChain(model, chain, frames, controllerTargets, poleTargets, targetWeights, poleWeights, controls);

            if (r != null)
            {
                resolved.add(r);
            }
        }

        if (resolved.isEmpty())
        {
            return;
        }

        LinkedHashSet<String> nodeSet = new LinkedHashSet<>();

        for (ResolvedChain r : resolved)
        {
            nodeSet.addAll(r.workIds().subList(0, r.workIds().size() - 1));
        }

        List<String> nodes = new ArrayList<>(nodeSet);
        nodes.sort(Comparator.comparingInt((String bone) -> depthOf(model, bone)));

        IKTree tree = new IKTree(nodes.size(), resolved.size());
        Map<String, Integer> nodeIndex = new HashMap<>(nodes.size() * 2);

        for (int i = 0; i < nodes.size(); i++)
        {
            nodeIndex.put(nodes.get(i), i);
        }

        for (int i = 0; i < nodes.size(); i++)
        {
            PivotFrame frame = frames.get(nodes.get(i));

            if (frame == null)
            {
                return;
            }

            IKJoint joint = tree.joints[i];
            joint.startPosition.set(frame.position());
            joint.startWorldRotation.set(frame.worldRotation());
            tree.startParentRotation[i].set(frame.parentRotation());

            if (sourceAngles(model, nodes.get(i), joint.startAngles) == null)
            {
                return;
            }

            joint.angles.set(joint.startAngles);
            tree.parentIndex[i] = nearestAncestor(model, nodes.get(i), nodeIndex);

            JointDoF dof = jointDoF == null ? null : jointDoF.get(nodes.get(i));

            if (dof != null)
            {
                applyDoF(joint, dof);
            }
        }

        IKTreeSolver.Pole[] poles = new IKTreeSolver.Pole[resolved.size()];

        for (int e = 0; e < resolved.size(); e++)
        {
            ResolvedChain r = resolved.get(e);
            List<String> workIds = r.workIds();
            PivotFrame effectorFrame = frames.get(workIds.get(workIds.size() - 1));
            Integer lastJoint = nodeIndex.get(workIds.get(workIds.size() - 2));
            Integer rootJoint = nodeIndex.get(workIds.get(0));

            if (effectorFrame == null || lastJoint == null || rootJoint == null)
            {
                return;
            }

            IKTree.Effector effector = tree.effector(e, lastJoint);
            effector.startPosition.set(effectorFrame.position());
            effector.weight = r.weight();

            Vector3f rootPosition = tree.joints[rootJoint].startPosition;
            float reach = chainReach(tree, rootJoint, lastJoint, effector.startPosition);

            effector.goal.set(IKTreeSolver.softGoal(rootPosition, reach, r.target(), r.softness()));

            if (r.tipTarget() != null)
            {
                Quaternionf tipLocal = evaluatedRotation(model, workIds.get(workIds.size() - 1));

                if (tipLocal != null)
                {
                    effector.orientGoal = new Quaternionf(r.tipTarget()).mul(tipLocal.conjugate());
                    effector.orientWeight = reach / (float) Math.PI;
                }
            }

            Vector3f polePoint = r.polePoint();

            if (r.pole() && polePoint == null)
            {
                polePoint = restVirtualPole(model, workIds, tree.startParentRotation[rootJoint], rootPosition, reach);
            }

            Vector3f materialUp = polePoint == null ? null : poleMaterialUp(model, workIds, r.chain().poleTarget(), tree.startParentRotation[rootJoint], tree.joints[rootJoint].startWorldRotation);

            poles[e] = polePoint == null || materialUp == null ? null : new IKTreeSolver.Pole(rootJoint, polePoint, r.poleAngle(), materialUp);
        }

        IKTreeSolver.solve(tree, poles, IKTreeSolver.Params.DEFAULT);
        writeTree(model, nodes, tree, resolved, frames);
    }

    private static float chainReach(IKTree tree, int rootJoint, int lastJoint, Vector3f effectorStart)
    {
        float total = effectorStart.distance(tree.joints[lastJoint].startPosition);
        int j = lastJoint;

        while (j != rootJoint && tree.parentIndex[j] >= 0)
        {
            int parent = tree.parentIndex[j];
            total += tree.joints[j].startPosition.distance(tree.joints[parent].startPosition);
            j = parent;
        }

        return total;
    }

    private static int nearestAncestor(IModel model, String bone, Map<String, Integer> nodeIndex)
    {
        String group = model.getParentGroupKey(bone);
        int depth = 0;

        while (group != null && !group.isEmpty() && depth < 256)
        {
            Integer index = nodeIndex.get(group);

            if (index != null)
            {
                return index;
            }

            String parent = model.getParentGroupKey(group);

            if (parent == null || parent.equals(group))
            {
                break;
            }

            group = parent;
            depth++;
        }

        return -1;
    }

    private static Vector3f sourceAngles(IModel model, String id, Vector3f dest)
    {
        RigBone bone = model.getBone(id);

        if (bone == null)
        {
            return null;
        }

        Vector3f channels = bone.getChannelRotation(dest);

        if (bone.getOrient() == null && bone.getBoneTransform().rotationMode != Transform.RotationMode.QUATERNION)
        {
            return channels;
        }

        return Matrices.toCompatibleEulerZYXRadians(bone.evaluatedRotation(), new Vector3f(channels), dest);
    }

    private static Quaternionf evaluatedRotation(IModel model, String id)
    {
        RigBone bone = model.getBone(id);

        return bone == null ? null : bone.evaluatedRotation();
    }

    private static boolean writeOrient(IModel model, String id, Quaternionf orient)
    {
        RigBone bone = model.getBone(id);

        if (bone == null)
        {
            return false;
        }

        bone.setOrient(orient);

        return true;
    }

    private static void applyDoF(IKJoint joint, JointDoF dof)
    {
        float toRad = (float) (Math.PI / 180D);

        joint.locked[0] = dof.lockX;
        joint.locked[1] = dof.lockY;
        joint.locked[2] = dof.lockZ;

        joint.limited[0] = dof.limitX;
        joint.limited[1] = dof.limitY;
        joint.limited[2] = dof.limitZ;

        joint.limitMin[0] = dof.minX * toRad;
        joint.limitMin[1] = dof.minY * toRad;
        joint.limitMin[2] = dof.minZ * toRad;

        joint.limitMax[0] = dof.maxX * toRad;
        joint.limitMax[1] = dof.maxY * toRad;
        joint.limitMax[2] = dof.maxZ * toRad;

        joint.stiffness[0] = dof.stiffnessX;
        joint.stiffness[1] = dof.stiffnessY;
        joint.stiffness[2] = dof.stiffnessZ;
    }

    private static RestChain restChain(IModel model, List<String> workIds, Quaternionf rootParentRotation)
    {
        if (workIds.size() < 2)
        {
            return null;
        }

        boolean bent = workIds.size() >= 3;

        if (model instanceof Model cubic)
        {
            ModelGroup root = cubic.getGroup(workIds.get(0));
            ModelGroup elbow = bent ? cubic.getGroup(workIds.get(1)) : null;
            ModelGroup effector = cubic.getGroup(workIds.get(workIds.size() - 1));

            if (root == null || effector == null || (bent && elbow == null))
            {
                return null;
            }

            Quaternionf restParent = cubicRestParentRotation(cubic, workIds.get(0));

            return new RestChain(root.initial.translate, elbow == null ? null : elbow.initial.translate, effector.initial.translate, new Quaternionf(rootParentRotation).mul(restParent.conjugate()));
        }
        else if (model instanceof BOBJModel bobj)
        {
            Map<String, BOBJBone> bones = bobj.getArmature().bones;
            BOBJBone root = bones.get(workIds.get(0));
            BOBJBone elbow = bent ? bones.get(workIds.get(1)) : null;
            BOBJBone effector = bones.get(workIds.get(workIds.size() - 1));

            if (root == null || effector == null || (bent && elbow == null))
            {
                return null;
            }

            Quaternionf bindParent = root.boneMat.getUnnormalizedRotation(new Quaternionf());

            return new RestChain(root.boneMat.getTranslation(new Vector3f()), elbow == null ? null : elbow.boneMat.getTranslation(new Vector3f()), effector.boneMat.getTranslation(new Vector3f()), new Quaternionf(rootParentRotation).mul(bindParent.conjugate()));
        }

        return null;
    }

    private static Vector3f restVirtualPole(IModel model, List<String> workIds, Quaternionf rootParentRotation, Vector3f rootPosition, float reach)
    {
        RestChain rest = restChain(model, workIds, rootParentRotation);

        if (rest == null)
        {
            return null;
        }

        Vector3f axis = new Vector3f(rest.effector()).sub(rest.root());

        if (axis.lengthSquared() < EPS * EPS)
        {
            return null;
        }

        axis.normalize();

        if (rest.elbow() == null)
        {
            return null;
        }

        Vector3f side = perpendicularTo(new Vector3f(rest.elbow()).sub(rest.root()), axis);

        if (side == null)
        {
            return null;
        }

        rest.lift().transform(side);

        return new Vector3f(rootPosition).fma(reach, side);
    }

    private static Vector3f poleMaterialUp(IModel model, List<String> workIds, String poleTarget, Quaternionf rootParentRotation, Quaternionf rootStartWorldRotation)
    {
        RestChain rest = restChain(model, workIds, rootParentRotation);

        if (rest == null)
        {
            return null;
        }

        Vector3f axis = new Vector3f(rest.effector()).sub(rest.root());

        if (axis.lengthSquared() < EPS * EPS)
        {
            return null;
        }

        axis.normalize();

        Vector3f poleRest = restPosition(model, poleTarget);
        Vector3f side = poleRest == null ? null : perpendicularTo(new Vector3f(poleRest).sub(rest.root()), axis);

        if (side == null && rest.elbow() != null)
        {
            side = perpendicularTo(new Vector3f(rest.elbow()).sub(rest.root()), axis);
        }

        if (side == null)
        {
            side = new Vector3f(axis).cross(0F, 0F, 1F);

            if (side.lengthSquared() < EPS * EPS)
            {
                side.set(axis).cross(0F, 1F, 0F);
            }

            side.normalize();
        }

        rest.lift().transform(side);

        return new Quaternionf(rootStartWorldRotation).conjugate().transform(side);
    }

    private static Vector3f restPosition(IModel model, String id)
    {
        if (id == null || id.isEmpty())
        {
            return null;
        }

        RigBone bone = model.getBone(id);

        return bone == null ? null : bone.getRestTranslation();
    }

    private static Quaternionf cubicRestParentRotation(Model cubic, String rootId)
    {
        Quaternionf rest = new Quaternionf();
        String id = cubic.getParentGroupKey(rootId);
        int guard = 0;

        while (id != null && !id.isEmpty() && guard++ < 256)
        {
            ModelGroup bone = cubic.getGroup(id);

            if (bone == null)
            {
                break;
            }

            rest = Matrices.toLocalRotationZYXDegrees(bone.initial.rotate).mul(rest);

            String parent = cubic.getParentGroupKey(id);

            if (parent == null || parent.equals(id))
            {
                break;
            }

            id = parent;
        }

        return rest;
    }

    private static void writeTree(IModel model, List<String> nodes, IKTree tree, List<ResolvedChain> resolved, Map<String, PivotFrame> frames)
    {
        int n = nodes.size();
        float[] nodeWeight = new float[n];

        for (int e = 0; e < resolved.size(); e++)
        {
            float weight = resolved.get(e).weight();

            for (int i = 0; i < n; i++)
            {
                if (tree.moves(e, i))
                {
                    nodeWeight[i] = Math.max(nodeWeight[i], weight);
                }
            }
        }

        Quaternionf[] blendedWorld = new Quaternionf[n];
        Quaternionf[] blendedParentOf = new Quaternionf[n];

        for (int i = 0; i < n; i++)
        {
            Quaternionf evaluated = evaluatedRotation(model, nodes.get(i));

            if (evaluated == null)
            {
                return;
            }

            Quaternionf solvedLocal = Matrices.toLocalRotationZYXRadians(tree.joints[i].angles);
            Quaternionf applied = nodeWeight[i] >= 1F - EPS ? solvedLocal : evaluated.slerp(solvedLocal, nodeWeight[i]);

            if (!writeOrient(model, nodes.get(i), applied))
            {
                return;
            }

            int parent = tree.parentIndex[i];
            Quaternionf blendedParent;

            if (parent < 0)
            {
                blendedParent = new Quaternionf(tree.startParentRotation[i]);
            }
            else
            {
                Quaternionf delta = new Quaternionf(blendedWorld[parent]).mul(new Quaternionf(tree.joints[parent].startWorldRotation).conjugate());
                blendedParent = delta.mul(tree.startParentRotation[i]);
            }

            blendedParentOf[i] = new Quaternionf(blendedParent);
            blendedWorld[i] = blendedParent.mul(applied, new Quaternionf());
        }

        for (int e = 0; e < resolved.size(); e++)
        {
            ResolvedChain r = resolved.get(e);

            if (r.tipTarget() == null)
            {
                continue;
            }

            List<String> workIds = r.workIds();
            String tipId = workIds.get(workIds.size() - 1);
            PivotFrame tipFrame = frames.get(tipId);
            Integer lastJoint = null;

            for (int i = 0; i < n; i++)
            {
                if (nodes.get(i).equals(workIds.get(workIds.size() - 2)))
                {
                    lastJoint = i;
                    break;
                }
            }

            if (tipFrame == null || lastJoint == null)
            {
                continue;
            }

            Quaternionf lastDelta = new Quaternionf(blendedWorld[lastJoint]).mul(new Quaternionf(tree.joints[lastJoint].startWorldRotation).conjugate());
            Quaternionf tipParent = lastDelta.mul(new Quaternionf(tipFrame.parentRotation()));
            Quaternionf tipLocal = tipParent.conjugate().mul(r.tipTarget());
            Quaternionf evaluated = evaluatedRotation(model, tipId);

            if (evaluated == null)
            {
                continue;
            }

            writeOrient(model, tipId, r.weight() >= 1F - EPS ? tipLocal : evaluated.slerp(tipLocal, r.weight()));
        }

        for (ResolvedChain r : resolved)
        {
            if (r.chain().stretch() || r.chain().squash())
            {
                stretchToTarget(model, nodes, tree, r, frames, blendedParentOf, blendedWorld);
            }
        }
    }

    private static void stretchToTarget(IModel model, List<String> nodes, IKTree tree, ResolvedChain r, Map<String, PivotFrame> frames, Quaternionf[] blendedParentOf, Quaternionf[] blendedWorld)
    {
        List<String> workIds = r.workIds();
        int lastJoint = indexOf(nodes, workIds.get(workIds.size() - 2));
        int effectorIndex = -1;

        for (int e = 0; e < tree.effectors.length; e++)
        {
            if (tree.effectors[e].joint == lastJoint)
            {
                effectorIndex = e;
                break;
            }
        }

        if (effectorIndex < 0 || lastJoint < 0)
        {
            return;
        }

        Quaternionf tipParent = null;
        PivotFrame tipFrame = frames.get(workIds.get(workIds.size() - 1));

        if (tipFrame != null)
        {
            tipParent = new Quaternionf(blendedWorld[lastJoint])
                .mul(new Quaternionf(tree.joints[lastJoint].startWorldRotation).conjugate())
                .mul(tipFrame.parentRotation());
        }

        Vector3f gap = new Vector3f(r.target()).sub(tree.effectors[effectorIndex].position).mul(r.weight());

        if (gap.lengthSquared() < EPS * EPS)
        {
            return;
        }

        int reach = StretchBones.getLast(model, workIds);
        Vector3f[] solved = new Vector3f[workIds.size()];

        for (int i = 0; i < workIds.size(); i++)
        {
            int node = indexOf(nodes, workIds.get(i));
            solved[i] = node >= 0 ? tree.joints[node].position
                : i == workIds.size() - 1 ? tree.effectors[effectorIndex].position : null;

            if (solved[i] == null)
            {
                return;
            }
        }

        boolean shortfall = fellShort(gap, solved[0], tree.effectors[effectorIndex].position);

        if (!(shortfall ? r.chain().stretch() : r.chain().squash()))
        {
            return;
        }

        float total = 0F;

        for (int i = 0; i < reach; i++)
        {
            total += solved[i].distance(solved[i + 1]);
        }

        boolean rootOnly = reach == 0;

        if (!rootOnly && total < EPS)
        {
            return;
        }

        Vector3f cumulative = new Vector3f();

        for (int i = rootOnly ? 0 : 1; i <= reach && i < workIds.size(); i++)
        {
            Vector3f share = rootOnly
                ? new Vector3f(gap)
                : new Vector3f(gap).mul(solved[i - 1].distance(solved[i]) / total);

            String bone = workIds.get(i);
            int node = indexOf(nodes, bone);
            Quaternionf parentFrame = node >= 0 && blendedParentOf[node] != null ? blendedParentOf[node] : tipParent;

            cumulative.add(share);
            writeStretchOffset(model, bone, frames.get(bone), parentFrame, share, cumulative);
        }

        /* The end of the chain goes along, though nothing of it is drawn: in a cubic model it does by itself */
        for (int i = reach + 1; i < workIds.size(); i++)
        {
            RigBone bone = model.getBone(workIds.get(i));

            if (bone != null && bone.usesWorldStretchOffset())
            {
                bone.setOffset(new Vector3f(cumulative));
            }
        }
    }

    private static boolean fellShort(Vector3f gap, Vector3f root, Vector3f tip)
    {
        Vector3f radial = new Vector3f(tip).sub(root);

        return radial.lengthSquared() < EPS * EPS || gap.dot(radial) >= 0F;
    }

    private static void writeStretchOffset(IModel model, String bone, PivotFrame frame, Quaternionf parentFrame, Vector3f share, Vector3f cumulative)
    {
        RigBone target = model.getBone(bone);

        if (target == null)
        {
            return;
        }

        if (target.usesWorldStretchOffset())
        {
            target.setOffset(new Vector3f(cumulative));
            return;
        }

        if (parentFrame == null)
        {
            return;
        }

        Vector3f local = new Quaternionf(parentFrame).conjugate().transform(new Vector3f(share));
        Vector3f scale = frame == null ? null : frame.scale();

        if (scale != null)
        {
            local.set(divide(local.x, scale.x), divide(local.y, scale.y), divide(local.z, scale.z));
        }

        target.setOffset(local);
    }

    private static float divide(float value, float by)
    {
        return Math.abs(by) < EPS ? value : value / by;
    }

    private static int indexOf(List<String> nodes, String bone)
    {
        for (int i = 0; i < nodes.size(); i++)
        {
            if (nodes.get(i).equals(bone))
            {
                return i;
            }
        }

        return -1;
    }

    static String autoTailId(IModel model, List<String> chainIds)
    {
        if (chainIds.size() < 4 || !(model instanceof Model cubic))
        {
            return null;
        }

        String lastId = chainIds.get(chainIds.size() - 1);
        ModelGroup last = cubic.getGroup(lastId);

        if (last == null || !last.cubes.isEmpty() || !last.meshes.isEmpty() || !last.children.isEmpty())
        {
            return null;
        }

        return lastId;
    }

    private static void shiftTargetForTail(Vector3f target, Quaternionf tipTarget, String effectorId, String tailId, Map<String, PivotFrame> frames)
    {
        PivotFrame eff = frames.get(effectorId);
        PivotFrame tail = frames.get(tailId);

        if (eff == null || tail == null || eff.worldRotation() == null)
        {
            return;
        }

        Vector3f offsetLocal = new Quaternionf(eff.worldRotation()).conjugate().transform(new Vector3f(tail.position()).sub(eff.position()));
        Vector3f shift = new Quaternionf(tipTarget).transform(offsetLocal);

        target.sub(shift);
    }

    private static Vector3f resolvePolePoint(boolean pole, String poleTarget, Map<String, PivotFrame> frames, Map<String, Vector3f> poleTargets, Map<String, Float> poleWeights)
    {
        if (!pole || poleTarget == null || poleTarget.isEmpty())
        {
            return null;
        }

        Vector3f override = poleTargets == null ? null : poleTargets.get(poleTarget);
        PivotFrame frame = frames.get(poleTarget);
        Vector3f config = frame == null ? null : new Vector3f(frame.position());

        if (override == null)
        {
            return config;
        }

        return config == null ? new Vector3f(override) : config.lerp(override, weightOf(poleWeights, poleTarget));
    }

    private static float weightOf(Map<String, Float> weights, String id)
    {
        return weights == null ? 1F : weights.getOrDefault(id, 1F);
    }

    private static Vector3f perpendicularTo(Vector3f v, Vector3f axis)
    {
        Vector3f out = new Vector3f(v);
        float dot = out.dot(axis);

        out.x -= axis.x * dot;
        out.y -= axis.y * dot;
        out.z -= axis.z * dot;

        return out.lengthSquared() < EPS * EPS ? null : out.normalize();
    }
}
