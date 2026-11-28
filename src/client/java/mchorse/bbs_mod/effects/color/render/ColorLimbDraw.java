package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.forms.renderers.model.ModelPoseSnapshot;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.model.LimbTarget;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Draws a model once for each different set of colour effects its limbs have: the limbs that no effect names take the
 * effects of the whole form, each named limb takes those and its own, and the limbs with the same effects are drawn
 * together, restricted to them (the groups of a cubic model, the bones of a BOBJ one). Without effects that name a
 * limb, or on a model with no limbs to tell apart, it is a single draw of the whole plan.
 */
public final class ColorLimbDraw
{
    private ColorLimbDraw()
    {}

    /**
     * @param model the instance of the model (or the model itself): with the instance, the groups made by the split of the materials of an OBJ part ({@code <bone>/material_<n>}) take the effects
     *              of the bone they came from, which is the limb a modifier names
     * @param draw draws the visible part of the model with the given plan
     */
    public static void run(Object model, ColorPassPlan plan, Consumer<ColorPassPlan> draw)
    {
        Map<String, String> owners = model instanceof ModelInstance instance ? instance.materialOwners : Map.of();

        if (model instanceof ModelInstance instance)
        {
            model = instance.model;
        }

        Set<String> limbs = plan.colorLimbs();

        if (limbs.isEmpty())
        {
            draw.accept(plan);

            return;
        }

        ColorPassPlan base = plan.forLimb(null);

        if (model instanceof Model cubic)
        {
            Map<ColorPassPlan, Set<ModelGroup>> groups = new LinkedHashMap<>();

            for (ModelGroup group : cubic.getAllGroups())
            {
                String key = LimbTarget.boneId(owners.getOrDefault(group.id, group.id));

                groups.computeIfAbsent(limbs.contains(key) ? plan.forLimb(key) : base, (p) -> new HashSet<>()).add(group);
            }

            ModelPoseSnapshot snapshot = ModelPoseSnapshot.capture(cubic.getAllGroups());

            for (Map.Entry<ColorPassPlan, Set<ModelGroup>> entry : groups.entrySet())
            {
                snapshot.restrictVisible(entry.getValue()::contains).during(() -> draw.accept(entry.getKey()));
            }
        }
        else if (model instanceof BOBJModel bobj && bobj.getVao() != null)
        {
            BOBJModelVAO vao = bobj.getVao();
            boolean[] previous = vao.getBoneFilter();
            Map<ColorPassPlan, boolean[]> bones = new LinkedHashMap<>();
            int count = bobj.getArmature().orderedBones.size();

            for (BOBJBone bone : bobj.getArmature().orderedBones)
            {
                String key = LimbTarget.boneId(bone.name);

                if (bone.index >= 0 && bone.index < count)
                {
                    bones.computeIfAbsent(limbs.contains(key) ? plan.forLimb(key) : base, (p) -> new boolean[count])[bone.index] = true;
                }
            }

            try
            {
                for (Map.Entry<ColorPassPlan, boolean[]> entry : bones.entrySet())
                {
                    vao.setBoneFilter(entry.getValue());
                    draw.accept(entry.getKey());
                }
            }
            finally
            {
                vao.setBoneFilter(previous);
            }
        }
        else
        {
            /* A model with no limbs to tell apart: only the effects that cover the whole form */
            draw.accept(base);
        }
    }
}
