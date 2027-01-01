package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

public final class ModelPivotFrames
{
    private ModelPivotFrames()
    {
    }

    public static void collect(IModel model, Set<String> wanted, Map<String, CubicRenderer.PivotFrame> out)
    {
        collect(model, wanted, out, null, false);
    }

    public static void collect(IModel model, Set<String> wanted, Map<String, CubicRenderer.PivotFrame> out, Matrix4f baseTransform)
    {
        collect(model, wanted, out, baseTransform, false);
    }

    public static void collect(IModel model, Set<String> wanted, Map<String, CubicRenderer.PivotFrame> out, Matrix4f baseTransform, boolean applyStretch)
    {
        if (model == null || wanted == null || wanted.isEmpty() || out == null)
        {
            return;
        }

        if (model instanceof Model cubic)
        {
            CubicRenderer.collectPivotFrames(cubic, wanted, out, baseTransform, applyStretch);
            return;
        }

        if (model instanceof BOBJModel bobj)
        {
            bobj.getArmature().setupMatrices();
            collectBobjPivotFrames(bobj, wanted, out, baseTransform);
        }
    }

    /**
     * The frames of some bones, with the stretch, for what places them one after another: nothing else of the model is worked out, so the other bones of
     * an armature stay as they were the last time.
     */
    public static Map<String, CubicRenderer.PivotFrame> get(IModel model, Set<String> wanted)
    {
        Map<String, CubicRenderer.PivotFrame> frames = new HashMap<>();

        if (model instanceof BOBJModel bobj)
        {
            Set<BOBJBone> placed = Collections.newSetFromMap(new IdentityHashMap<>());

            wanted.forEach((id) -> place(bobj.getArmature().bones.get(id), placed));
            collectBobjPivotFrames(bobj, wanted, frames, null);
        }
        else
        {
            collect(model, wanted, frames, null, true);
        }

        return frames;
    }

    /** The ones a bone hangs from go first. */
    private static void place(BOBJBone bone, Set<BOBJBone> placed)
    {
        if (bone != null && placed.add(bone))
        {
            place(bone.parentBone, placed);
            bone.compute();
        }
    }

    private static void collectBobjPivotFrames(BOBJModel model, Set<String> wanted, Map<String, CubicRenderer.PivotFrame> out, Matrix4f baseTransform)
    {
        Vector3f baseTranslation = null;
        Quaternionf baseRotation = null;

        if (baseTransform != null)
        {
            baseTranslation = baseTransform.getTranslation(new Vector3f());
            baseRotation = baseTransform.getUnnormalizedRotation(new Quaternionf());
        }

        for (BOBJBone bone : model.getArmature().orderedBones)
        {
            if (bone == null || !wanted.contains(bone.name))
            {
                continue;
            }

            Vector3f position = bone.originMat.getTranslation(new Vector3f());
            Quaternionf parentRotation = bone.originMat.getUnnormalizedRotation(new Quaternionf());
            Quaternionf worldRotation = bone.mat.getUnnormalizedRotation(new Quaternionf());
            Vector3f scale = bone.originMat.getScale(new Vector3f());

            if (baseRotation != null && baseTranslation != null)
            {
                baseRotation.transform(position);
                position.add(baseTranslation);

                parentRotation = new Quaternionf(baseRotation).mul(parentRotation);
                worldRotation = new Quaternionf(baseRotation).mul(worldRotation);
            }

            out.put(bone.name, new CubicRenderer.PivotFrame(position, parentRotation, worldRotation, scale));
        }
    }
}
