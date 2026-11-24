package mchorse.bbs_mod.modifiers;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.ModifierTargetFilter;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Re-links Limb targets that no longer resolve (their body part was deleted and
 * an identical one added, so it has a new persistent id) to another body part.
 * Only the body-part chain changes: a target whose bone, or {@code self}, does
 * not exist on the new part is left untouched and stays an orphan. Zero-UI.
 */
public final class ModifierTargetRelink
{
    private ModifierTargetRelink()
    {
    }

    /**
     * Persistent-id chain of a target ({@code a/b/}), or {@code null} when the id
     * is not a valid target.
     */
    public static String chainOf(String targetId)
    {
        LimbTarget target = LimbTarget.parse(targetId);

        if (target == null)
        {
            return null;
        }

        StringBuilder chain = new StringBuilder();

        for (String id : target.getChain())
        {
            chain.append(id).append('/');
        }

        return chain.toString();
    }

    /**
     * @param targets  every target stored on the modifier
     * @param resolved every id that resolves in the owner tree
     * @param fromChain chain ({@link #chainOf}) of the orphans to move
     * @param toPrefix  prefix of the form that receives them ({@code bp/<id>/…/}, empty for the owner)
     * @param onlyId    restrict to one orphan, or {@code null} for all with {@code fromChain}
     * @return old id to new id; empty when nothing can be moved
     */
    public static Map<String, String> plan(
        Set<String> targets,
        Set<String> resolved,
        String fromChain,
        String toPrefix,
        String onlyId
    )
    {
        Map<String, String> renames = new HashMap<>();

        if (targets == null || resolved == null || fromChain == null || toPrefix == null)
        {
            return renames;
        }

        for (String target : targets)
        {
            if ((onlyId != null && !onlyId.equals(target)) || resolved.contains(target))
            {
                continue;
            }

            LimbTarget parsed = LimbTarget.parse(target);

            if (parsed == null || !fromChain.equals(chainOf(target)))
            {
                continue;
            }

            String id = toPrefix + (parsed.isSelf() ? LimbTarget.SELF_SEGMENT : LimbTarget.LIMB_SEGMENT + "/" + parsed.getBone());

            if (resolved.contains(id) && !targets.contains(id))
            {
                renames.put(target, id);
            }
        }

        return renames;
    }

    /**
     * Applies a {@link #plan}: rewrites the targets and renames the keyed
     * {@code targets/} weights and {@code phase/limb/} extras of the instance.
     *
     * @param maps keyframe maps of the host, or {@code null} when nothing is keyed
     */
    public static void apply(
        ModifierTargetFilter filter,
        ModifierKeyframeMaps maps,
        String instanceId,
        Map<String, String> renames
    )
    {
        if (filter == null || renames == null || renames.isEmpty())
        {
            return;
        }

        Set<String> next = new HashSet<>(filter.targets.get());

        for (Map.Entry<String, String> entry : renames.entrySet())
        {
            next.remove(entry.getKey());
            next.add(entry.getValue());
        }

        filter.targets.set(next);

        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        Map<String, String> channels = new HashMap<>();

        for (ModifierKeyframeBank bank : ModifierKeyframeBank.values())
        {
            for (Map.Entry<String, String> entry : renames.entrySet())
            {
                channels.put(
                    ModifierKeyframePaths.targetPath(instanceId, bank, entry.getKey()),
                    ModifierKeyframePaths.targetPath(instanceId, bank, entry.getValue())
                );
            }
        }

        /* Per-target limb tracks of every param of the instance. */
        String instancePrefix = ModifierKeyframePaths.instancePrefix(instanceId);

        maps.forEachPath((path) ->
        {
            String param = ModifierKeyframePaths.perTargetParamOf(path);

            if (!path.startsWith(instancePrefix) || param.isEmpty()
                || !ModifierKeyframePaths.isPerTargetLimbPath(path, param))
            {
                return;
            }

            String target = renames.get(ModifierKeyframePaths.extractPerTargetLimbId(path, param));

            if (target != null)
            {
                channels.put(path, ModifierKeyframePaths.perTargetLimbPath(
                    instanceId, ModifierKeyframePaths.extractBank(path), param, target
                ));
            }
        });

        maps.renameChannels(channels);
    }
}
