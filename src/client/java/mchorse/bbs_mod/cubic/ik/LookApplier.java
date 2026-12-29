package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;
import mchorse.bbs_mod.cubic.render.ModelPivotFrames;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Makes the bones that look at something look at it, once the chains have moved the body. */
final class LookApplier
{
    private static final float PIXELS = 16F;

    private LookApplier()
    {}

    static void apply(IModel model, List<ModelIKCache.CompiledChain> chains, Map<String, Vector3f> targets, Map<String, Float> targetWeights, Map<String, IKControl> controls)
    {
        /* The bones above go first: an eye goes with the head that looks too */
        Map<Integer, List<ModelIKCache.CompiledChain>> levels = new TreeMap<>();

        for (ModelIKCache.CompiledChain chain : chains)
        {
            IKControl control = controls.getOrDefault(chain.tip(), IKControl.DEFAULT);

            if (chain.mode() == IKMode.LOOK && control.enabled && control.weight > 0F)
            {
                levels.computeIfAbsent(getDepth(model.getBone(chain.tip())), (depth) -> new ArrayList<>()).add(chain);
            }
        }

        for (List<ModelIKCache.CompiledChain> level : levels.values())
        {
            Map<String, PivotFrame> frames = new HashMap<>();
            Set<String> wanted = new HashSet<>();

            for (ModelIKCache.CompiledChain chain : level)
            {
                wanted.add(chain.tip());
                wanted.add(chain.target());
            }

            ModelPivotFrames.collect(model, wanted, frames);

            for (String target : level.stream().map(ModelIKCache.CompiledChain::target).distinct().toList())
            {
                ModelIKRuntime.moveTarget(frames, target, targets, targetWeights);
            }

            for (ModelIKCache.CompiledChain chain : level)
            {
                look(model, chain, frames, Math.min(1F, controls.getOrDefault(chain.tip(), IKControl.DEFAULT).weight));
            }
        }
    }

    private static int getDepth(RigBone bone)
    {
        int depth = 0;

        for (RigBone parent = bone.getParentBone(); parent != null; parent = parent.getParentBone())
        {
            depth += 1;
        }

        return depth;
    }

    private static void look(IModel model, ModelIKCache.CompiledChain chain, Map<String, PivotFrame> frames, float weight)
    {
        PivotFrame frame = frames.get(chain.tip());
        PivotFrame target = frames.get(chain.target());

        if (frame == null || target == null)
        {
            return;
        }

        RigBone bone = model.getBone(chain.tip());
        Matrix4f rest = RestFrames.get(bone);
        Vector3f ahead = RestFrames.get(model.getBone(chain.target())).getTranslation(new Vector3f()).sub(rest.getTranslation(new Vector3f()));

        rest.getUnnormalizedRotation(new Quaternionf()).conjugate().transform(ahead);

        /* From where the bone would be without its pose, so sliding does not change where it looks from */
        Vector3f moved = getMoved(bone).mul(frame.scale());
        Vector3f direction = new Quaternionf(frame.parentRotation()).conjugate().transform(new Vector3f(target.position()).sub(frame.position())).add(moved);

        if (chain.look().slide())
        {
            slide(bone, ahead, LookSolver.slide(ahead, direction, chain.look(), isMirrored(bone)), weight);
        }
        else
        {
            Quaternionf turned = LookSolver.turn(ahead, direction, chain.look()).mul(RestFrames.getRotation(bone));

            bone.setOrient(weight >= 1F ? turned : bone.evaluatedRotation().slerp(turned, weight));
        }
    }

    private static void slide(RigBone bone, Vector3f ahead, Vector3f slide, float weight)
    {
        Vector3f translate = bone.getBoneTransform().translate;
        int front = LookSolver.getFront(ahead);

        for (int axis : new int[] {LookSolver.getSide(front), LookSolver.getHeight(front)})
        {
            float place = getRest(bone, axis) + slide.get(axis) / getPixels(bone);

            translate.setComponent(axis, translate.get(axis) + (place - translate.get(axis)) * weight);
        }
    }

    /** What the pose moved the bone, in blocks along the axes of its frame. */
    private static Vector3f getMoved(RigBone bone)
    {
        Transform transform = bone.getBoneTransform();
        Vector3f moved = new Vector3f();

        for (int i = 0; i < 3; i++)
        {
            moved.setComponent(i, (transform.translate.get(i) - getRest(bone, i)) * getPixels(bone) / PIXELS);
        }

        if (isMirrored(bone))
        {
            moved.x = -moved.x;
        }

        return moved;
    }

    private static float getRest(RigBone bone, int axis)
    {
        return bone instanceof ModelGroup group ? group.initial.translate.get(axis) : 0F;
    }

    private static boolean isMirrored(RigBone bone)
    {
        return bone instanceof ModelGroup;
    }

    /** The pixels in a unit of the pose of a bone. */
    private static float getPixels(RigBone bone)
    {
        return bone instanceof ModelGroup ? 1F : PIXELS;
    }
}
