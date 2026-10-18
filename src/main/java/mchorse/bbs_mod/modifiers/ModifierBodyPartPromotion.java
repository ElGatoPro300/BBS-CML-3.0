package mchorse.bbs_mod.modifiers;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierOwnershipTransfer.PromoteTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Moves a modifier stored in a nested body-part form to the film / state
 * contexts when it is removed while it still has keys. Context modifiers are
 * owned by the root form, so the clone is retargeted: Form scope becomes the
 * {@code self} target of the body part, Limb targets get the body-part chain
 * prefix, and the keyed {@code targets/} and {@code phase/limb/} channels are
 * renamed the same way. Zero-UI, no Minecraft.
 */
public final class ModifierBodyPartPromotion
{
    public enum Result
    {
        /** Nothing received the modifier. */
        NONE,
        PROMOTED,
        /** Promoted, but scope keys that cannot be kept were dropped. */
        PROMOTED_SCOPE_KEYS_DROPPED
    }

    private ModifierBodyPartPromotion()
    {
    }

    /**
     * Form and Limb modifiers can be retargeted; Replay / Clip ones cannot yet.
     */
    public static boolean canRetarget(Modifier modifier)
    {
        if (modifier == null)
        {
            return false;
        }

        ModifierScope scope = modifier.targetFilter.getScope();

        return scope == ModifierScope.FORM || scope == ModifierScope.LIMB;
    }

    /**
     * Clone with the same instance id, Limb scope and prefixed targets.
     *
     * @param prefix body-part chain from the root form ({@code bp/<id>/…/})
     * @return {@code null} when the modifier cannot be retargeted
     */
    public static Modifier retargetedClone(Modifier source, String prefix)
    {
        if (!canRetarget(source) || prefix == null || prefix.isEmpty())
        {
            return null;
        }

        Modifier clone = ModifierOwnershipTransfer.clonePreservingInstanceId(source);

        if (clone == null)
        {
            return null;
        }

        Set<String> targets = new HashSet<>();

        if (source.targetFilter.getScope() == ModifierScope.FORM)
        {
            targets.add(prefix + LimbTarget.SELF_SEGMENT);
        }
        else
        {
            for (String target : source.targetFilter.targets.get())
            {
                if (LimbTarget.parse(target) != null)
                {
                    targets.add(prefix + target);
                }
            }
        }

        clone.targetFilter.scope.set(ModifierScope.LIMB.id);
        clone.targetFilter.targets.set(targets);

        return clone;
    }

    /**
     * Renames the keyed target weights and limb phase extras of one instance
     * and reconciles its scope weights with the new Limb scope.
     *
     * @return {@code true} when non-empty scope keys had to be dropped
     */
    public static boolean rekey(ModifierKeyframeMaps maps, String instanceId, String prefix, ModifierScope original)
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return false;
        }

        String instancePrefix = ModifierKeyframePaths.instancePrefix(instanceId);
        Map<String, String> renames = new HashMap<>();
        List<String> paths = new ArrayList<>();

        maps.forEachPath((path) ->
        {
            if (path.startsWith(instancePrefix))
            {
                paths.add(path);
            }
        });

        for (String path : paths)
        {
            ModifierKeyframeBank bank = ModifierKeyframePaths.extractBank(path);

            if (ModifierKeyframePaths.isTargetPath(path))
            {
                String id = ModifierKeyframePaths.extractTargetLimbPath(path);

                renames.put(path, ModifierKeyframePaths.targetPath(instanceId, bank, prefix + id));
            }
            else if (ModifierKeyframePaths.isPhaseLimbPath(path))
            {
                String id = ModifierKeyframePaths.extractPhaseLimbPath(path);

                renames.put(path, ModifierKeyframePaths.phaseLimbPath(instanceId, bank, prefix + id));
            }
        }

        boolean dropped = reconcileScopeKeys(maps, instanceId, original, renames);

        maps.renameChannels(renames);

        return dropped;
    }

    /**
     * Form scope keyed weight becomes the Limb weight when no Limb weight is
     * keyed; Replay and any weight that would leak Form scope onto the root are
     * removed.
     */
    private static boolean reconcileScopeKeys(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierScope original,
        Map<String, String> renames
    )
    {
        boolean dropped = false;
        List<String> remove = new ArrayList<>();

        for (ModifierKeyframeBank bank : ModifierKeyframeBank.values())
        {
            String form = ModifierKeyframePaths.scopeFormPath(instanceId, bank);
            String limb = ModifierKeyframePaths.scopeLimbPath(instanceId, bank);
            String replay = ModifierKeyframePaths.scopeReplayPath(instanceId, bank);
            boolean formKeys = nonEmpty(maps.get(form));
            boolean limbKeys = nonEmpty(maps.get(limb));

            if (nonEmpty(maps.get(replay)))
            {
                dropped = true;
            }

            remove.add(replay);

            if (original == ModifierScope.FORM && formKeys && !limbKeys)
            {
                remove.add(limb);
                renames.put(form, limb);

                continue;
            }

            if (formKeys && (original != ModifierScope.FORM || limbKeys))
            {
                dropped = true;
            }

            if (original == ModifierScope.FORM && limbKeys && formKeys)
            {
                remove.add(limb);
            }

            remove.add(form);
        }

        maps.removeChannels(remove);

        return dropped;
    }

    private static boolean nonEmpty(KeyframeChannel<?> channel)
    {
        return channel != null && !channel.isEmpty();
    }

    /**
     * Clones {@code source} into every target context stack that lacks its
     * instance id (retargeted), re-keys that context's channels, then removes
     * the modifier from {@code ownerForm}.
     */
    public static Result promote(Form ownerForm, String prefix, Modifier source, List<PromoteTarget> targets)
    {
        if (ownerForm == null || !canRetarget(source) || targets == null || targets.isEmpty())
        {
            return Result.NONE;
        }

        String instanceId = source.instanceId.get();
        ModifierScope original = source.targetFilter.getScope();
        boolean any = false;
        boolean dropped = false;

        for (PromoteTarget target : targets)
        {
            if (target == null || target.contextStack() == null)
            {
                continue;
            }

            if (target.contextStack().findByInstanceId(instanceId) != null)
            {
                any = true;

                continue;
            }

            Modifier clone = retargetedClone(source, prefix);

            if (clone == null)
            {
                continue;
            }

            target.contextStack().addModifier(clone);
            dropped |= rekey(target.maps(), instanceId, prefix, original);
            any = true;
        }

        if (!any)
        {
            return Result.NONE;
        }

        ownerForm.modifiers.removeModifier(source);

        return dropped ? Result.PROMOTED_SCOPE_KEYS_DROPPED : Result.PROMOTED;
    }
}
