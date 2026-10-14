package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Shake Phase extras under {@code phase/limb/…} and {@code phase/bindings/…}.
 * Empty channels resolve to {@code 0} — never the general {@code phase} default.
 */
public final class ModifierPhaseExtras
{
    private ModifierPhaseExtras()
    {
    }

    /**
     * Per-limb additive phase. Missing/empty channel → {@code 0}.
     */
    public static float resolveLimb(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String limbPath,
        float tick
    )
    {
        if (limbPath == null || limbPath.isEmpty())
        {
            return 0F;
        }

        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);
        String path = ModifierKeyframePaths.phaseLimbPath(instanceId, bank, limbPath);

        return ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, 0F);
    }

    /**
     * Per-binding additive phase (numeric / form-value / pose binding root).
     */
    public static float resolveBinding(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String bindingId,
        float tick
    )
    {
        if (bindingId == null || bindingId.isEmpty())
        {
            return 0F;
        }

        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);
        String path = ModifierKeyframePaths.phaseBindingPath(instanceId, bank, bindingId);

        return ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, 0F);
    }

    /**
     * Pose bone extra only (does not include binding phase). Missing → {@code 0}.
     */
    public static float resolveBindingBone(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String bindingId,
        String boneName,
        float tick
    )
    {
        if (bindingId == null || bindingId.isEmpty() || boneName == null || boneName.isEmpty())
        {
            return 0F;
        }

        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);
        String path = ModifierKeyframePaths.phaseBindingBonePath(
            instanceId, bank, bindingId, boneName
        );

        return ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, 0F);
    }

    /**
     * Pose apply: binding phase + per-bone phase.
     */
    public static float resolvePoseBoneExtra(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String bindingId,
        String boneName,
        float tick
    )
    {
        return resolveBinding(context, maps, instanceId, bindingId, tick)
            + resolveBindingBone(context, maps, instanceId, bindingId, boneName, tick);
    }

    /**
     * Limb paths that warrant a Phase dope sheet: instance target filter members
     * plus any existing {@code phase/limb/…} channels (so keyed extras stay visible).
     */
    public static List<String> collectVisibleLimbPaths(
        ModifierKeyframeMaps maps,
        String instanceId,
        Set<String> formTargets
    )
    {
        Set<String> out = new HashSet<>();

        if (formTargets != null)
        {
            for (String raw : formTargets)
            {
                String normalized = ModifierTargetWeights.normalizeTargetId(raw);

                if (!normalized.isEmpty())
                {
                    out.add(normalized);
                }
            }
        }

        if (maps != null && instanceId != null && !instanceId.isEmpty())
        {
            ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
            String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);

            maps.forEachPath((path) ->
            {
                if (path == null || !path.startsWith(prefix) || !ModifierKeyframePaths.isPhaseLimbPath(path))
                {
                    return;
                }

                String limbPath = ModifierKeyframePaths.extractPhaseLimbPath(path);
                KeyframeChannel<?> channel = maps.get(path);

                if (!limbPath.isEmpty() && channel != null)
                {
                    out.add(limbPath);
                }
            });
        }

        return sorted(out);
    }

    /**
     * Replay binding ids that warrant a binding-level Phase sheet (every binding
     * on the stack instance, plus orphan keyed {@code phase/bindings/…} channels).
     */
    public static List<String> collectVisibleBindingIds(Modifier modifier, ModifierKeyframeMaps maps)
    {
        Set<String> out = new HashSet<>();

        if (modifier != null)
        {
            for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
            {
                String id = binding.bindingId.get();

                if (id != null && !id.isEmpty())
                {
                    out.add(id);
                }
            }
        }

        if (maps != null && modifier != null)
        {
            String instanceId = modifier.instanceId.get();
            ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
            String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);

            maps.forEachPath((path) ->
            {
                if (path == null || !path.startsWith(prefix) || !ModifierKeyframePaths.isPhaseBindingPath(path))
                {
                    return;
                }

                String bindingId = ModifierKeyframePaths.extractPhaseBindingId(path);

                if (!bindingId.isEmpty())
                {
                    out.add(bindingId);
                }
            });
        }

        return sorted(out);
    }

    /**
     * Pose bone names for Phase sheets under one binding (selected bones + keyed
     * {@code phase/bindings/&lt;id&gt;/bones/…}).
     */
    public static List<String> collectVisibleBindingBones(
        ModifierReplayBinding binding,
        ModifierKeyframeMaps maps,
        String instanceId
    )
    {
        Set<String> out = new HashSet<>();

        if (binding != null && binding.getKind() == ModifierReplayBindingKind.POSE_TRACK)
        {
            Set<String> bones = binding.bones.get();

            if (bones != null)
            {
                for (String bone : bones)
                {
                    if (bone != null && !bone.isEmpty())
                    {
                        out.add(bone);
                    }
                }
            }
        }

        if (maps != null && binding != null && instanceId != null && !instanceId.isEmpty())
        {
            String bindingId = binding.bindingId.get();
            ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
            String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);

            maps.forEachPath((path) ->
            {
                if (path == null || !path.startsWith(prefix)
                    || !ModifierKeyframePaths.isPhaseBindingBonePath(path))
                {
                    return;
                }

                if (!bindingId.equals(ModifierKeyframePaths.extractPhaseBindingId(path)))
                {
                    return;
                }

                String bone = ModifierKeyframePaths.extractPhaseBindingBone(path);

                if (!bone.isEmpty())
                {
                    out.add(bone);
                }
            });
        }

        return sorted(out);
    }

    private static List<String> sorted(Set<String> out)
    {
        if (out.isEmpty())
        {
            return List.of();
        }

        List<String> list = new ArrayList<>(out);

        Collections.sort(list);

        return list;
    }
}
