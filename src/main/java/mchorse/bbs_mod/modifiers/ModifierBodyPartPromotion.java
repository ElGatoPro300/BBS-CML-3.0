package mchorse.bbs_mod.modifiers;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierOwnershipTransfer.PromoteTarget;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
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
     * Form, Limb and Replay modifiers can be retargeted; Clip ones cannot.
     */
    public static boolean canRetarget(Modifier modifier)
    {
        if (modifier == null || modifier.locked.get())
        {
            return false;
        }

        ModifierScope scope = modifier.targetFilter.getScope();

        return scope == ModifierScope.FORM || scope == ModifierScope.LIMB || scope == ModifierScope.REPLAY;
    }

    /**
     * Aims a freshly created context modifier at a body part: Limb scope with
     * the {@code self} target of that part (the same shape a promotion
     * produces). Types without Limb scope are left as they are.
     *
     * @param prefix body-part chain from the root form ({@code bp/<id>/…/})
     */
    public static void aimAtBodyPart(Modifier modifier, String prefix)
    {
        if (modifier == null || prefix == null || prefix.isEmpty())
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        if (type == null || !type.supportsScope(ModifierScope.LIMB))
        {
            return;
        }

        modifier.targetFilter.scope.set(ModifierScope.LIMB.id);
        modifier.targetFilter.targets.set(new HashSet<>(Set.of(prefix + LimbTarget.SELF_SEGMENT)));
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
            targets.addAll(prefixed(source.targetFilter.targets.get(), prefix));
        }

        if (source.targetFilter.getScope() == ModifierScope.REPLAY)
        {
            /* Replay scope stays; its Limb targets were prefixed above like Limb scope. */
            retargetBindings(clone, LimbTarget.chainPath(prefix));
        }
        else
        {
            clone.targetFilter.scope.set(ModifierScope.LIMB.id);
        }

        clone.targetFilter.targets.set(targets);
        clone.otherLimbs().forEach((limbs) -> limbs.set(prefixed(limbs.get(), prefix)));

        return clone;
    }

    private static Set<String> prefixed(Set<String> targets, String prefix)
    {
        Set<String> prefixed = new HashSet<>();

        for (String target : targets)
        {
            if (LimbTarget.parse(target) != null)
            {
                prefixed.add(prefix + target);
            }
        }

        return prefixed;
    }

    /**
     * Property and pose bindings get the body-part path of their owner as prefix
     * (paths become relative to the root form); entity-channel bindings are
     * removed because the root form's stack would apply them to the entity.
     */
    private static void retargetBindings(Modifier clone, String uidPath)
    {
        List<ModifierReplayBinding> drop = new ArrayList<>();

        for (ModifierReplayBinding binding : clone.replayBindings.getAllTyped())
        {
            if (isEntityChannel(binding))
            {
                drop.add(binding);

                continue;
            }

            String path = binding.targetPath.get();

            if (path == null || path.isEmpty())
            {
                path = binding.getKind() == ModifierReplayBindingKind.POSE_TRACK ? "pose" : "";
            }

            if (!path.isEmpty())
            {
                binding.targetPath.set(uidPath + path);
            }
        }

        for (ModifierReplayBinding binding : drop)
        {
            clone.replayBindings.removeBinding(binding);
        }
    }

    /** Numeric track outside the properties families: player / action channels. */
    private static boolean isEntityChannel(ModifierReplayBinding binding)
    {
        if (binding.getKind() != ModifierReplayBindingKind.NUMERIC_TRACK)
        {
            return false;
        }

        String family = binding.timelineFamily.get();

        return !"props".equals(family) && !"properties".equals(family);
    }

    /**
     * Ids of the bindings {@link #retargetedClone} leaves out, so their keyed
     * companion channels can be cleared.
     */
    private static List<String> droppedBindingIds(Modifier source)
    {
        List<String> ids = new ArrayList<>();

        if (source.targetFilter.getScope() != ModifierScope.REPLAY)
        {
            return ids;
        }

        for (ModifierReplayBinding binding : source.replayBindings.getAllTyped())
        {
            if (isEntityChannel(binding))
            {
                ids.add(binding.bindingId.get());
            }
        }

        return ids;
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
            if (ModifierKeyframePaths.isTargetPath(path))
            {
                String id = ModifierKeyframePaths.extractTargetLimbPath(path);

                renames.put(path, ModifierKeyframePaths.targetPath(instanceId, prefix + id));
            }
            else if (!ModifierKeyframePaths.perTargetParamOf(path).isEmpty()
                && ModifierKeyframePaths.isPerTargetLimbPath(path, ModifierKeyframePaths.perTargetParamOf(path)))
            {
                String param = ModifierKeyframePaths.perTargetParamOf(path);
                String id = ModifierKeyframePaths.extractPerTargetLimbId(path, param);

                renames.put(path, ModifierKeyframePaths.perTargetLimbPath(instanceId, param, prefix + id));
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

        String form = ModifierKeyframePaths.scopeFormPath(instanceId);
        String limb = ModifierKeyframePaths.scopeLimbPath(instanceId);
        String replay = ModifierKeyframePaths.scopeReplayPath(instanceId);
        boolean formKeys = nonEmpty(maps.get(form));
        boolean limbKeys = nonEmpty(maps.get(limb));

        if (original == ModifierScope.REPLAY)
        {
            /* Replay and Limb weights stay; a Form weight would leak onto the root. */
            dropped = formKeys;
            remove.add(form);
        }
        else
        {
            dropped = nonEmpty(maps.get(replay));
            remove.add(replay);

            if (original == ModifierScope.FORM && formKeys && !limbKeys)
            {
                remove.add(limb);
                renames.put(form, limb);
            }
            else
            {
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

            if (clone instanceof ConstraintModifier constraint)
            {
                constraint.moveToRoot(FormUtils.getPath(ownerForm), target.maps());
            }

            target.contextStack().addModifier(clone);
            dropped |= rekey(target.maps(), instanceId, prefix, original);

            for (String bindingId : droppedBindingIds(source))
            {
                target.maps().removeChannelsForReplayBinding(instanceId, bindingId);
            }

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
