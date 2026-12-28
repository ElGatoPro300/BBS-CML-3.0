package mchorse.bbs_mod.modifiers;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Inverse of {@link ModifierBodyPartPromotion}: moves a film / state modifier
 * whose Limb targets all sit inside one body part into that body part's own
 * form stack. The chain prefix is removed from the targets, a lone {@code self}
 * target becomes Form scope, and the keyed {@code targets/}, {@code phase/limb/}
 * and scope channels follow. Keys and instance id are kept. Zero-UI.
 */
public final class ModifierBodyPartDemotion
{
    private ModifierBodyPartDemotion()
    {
    }

    /**
     * Chain prefix ({@code bp/a/bp/b/}) shared by every target, or {@code null}
     * when the targets are empty, include the root form, or span several parts.
     */
    public static String commonPrefix(Set<String> targets)
    {
        if (targets == null || targets.isEmpty())
        {
            return null;
        }

        String prefix = null;

        for (String target : targets)
        {
            LimbTarget parsed = LimbTarget.parse(target);

            if (parsed == null || parsed.isOwnerLevel())
            {
                return null;
            }

            String chain = "";

            for (String id : parsed.getChain())
            {
                chain = LimbTarget.childPrefix(chain, id);
            }

            if (prefix == null)
            {
                prefix = chain;
            }
            else if (!prefix.equals(chain))
            {
                return null;
            }
        }

        return prefix;
    }

    /** Targets re-expressed relative to the body part ({@code prefix} removed). */
    public static Set<String> stripTargets(Set<String> targets, String prefix)
    {
        Set<String> out = new HashSet<>();

        for (String target : targets)
        {
            out.add(target.substring(prefix.length()));
        }

        return out;
    }

    /** Whether the stripped targets are only the base transform of the part. */
    public static boolean isSelfOnly(Set<String> stripped)
    {
        return stripped.size() == 1 && stripped.contains(LimbTarget.SELF_SEGMENT);
    }

    /**
     * @return {@code true} when {@code modifier} can move into a body part form
     */
    public static boolean canDemote(Modifier modifier)
    {
        return modifier != null
            && !modifier.locked.get()
            && modifier.targetFilter.getScope() == ModifierScope.LIMB
            && commonPrefix(modifier.targetFilter.targets.get()) != null
            && areInside(modifier, commonPrefix(modifier.targetFilter.targets.get()));
    }

    /** Whether the other limbs it keeps are of the body part too: out of it there would be no way to tell them. */
    private static boolean areInside(Modifier modifier, String prefix)
    {
        return modifier.otherLimbs().stream().flatMap((limbs) -> limbs.get().stream()).allMatch((limb) -> limb.startsWith(prefix));
    }

    /**
     * Form at the end of {@code prefix} below {@code root}, or {@code null}.
     */
    public static Form findForm(Form root, String prefix)
    {
        Form current = root;
        String[] segments = prefix.split("/");

        for (int i = 1; i < segments.length && current != null; i += 2)
        {
            Form next = null;

            for (BodyPart part : current.parts.getAllTyped())
            {
                if (segments[i].equals(part.getUid()))
                {
                    next = part.getForm();

                    break;
                }
            }

            current = next;
        }

        return current;
    }

    /**
     * Moves {@code modifier} from {@code contextStack} into the form its targets
     * point at (appended to that form's stack), clearing its anchors.
     *
     * @return {@code false} when nothing moved (not eligible, form missing)
     */
    public static boolean demote(Form root, ModifierStack contextStack, Modifier modifier, ModifierKeyframeMaps maps)
    {
        if (root == null || contextStack == null || !canDemote(modifier))
        {
            return false;
        }

        String prefix = commonPrefix(modifier.targetFilter.targets.get());
        Form owner = findForm(root, prefix);

        /* Checked before anything moves: a type the form stack does not take would be removed from the context and lost */
        if (owner == null || owner == root || !owner.modifiers.accepts(modifier))
        {
            return false;
        }

        String instanceId = modifier.instanceId.get();
        Set<String> stripped = stripTargets(modifier.targetFilter.targets.get(), prefix);
        boolean formScope = isSelfOnly(stripped);

        rekey(maps, instanceId, prefix, formScope);

        if (formScope)
        {
            modifier.targetFilter.scope.set(ModifierScope.FORM.id);
            modifier.targetFilter.targets.set(new HashSet<>());
        }
        else
        {
            modifier.targetFilter.targets.set(stripped);
        }

        modifier.otherLimbs().forEach((limbs) -> limbs.set(stripTargets(limbs.get(), prefix)));
        contextStack.removeModifier(modifier);
        modifier.runsBefore.set("");
        modifier.runsAfter.set("");

        if (owner.modifiers.findByInstanceId(instanceId) == null)
        {
            owner.modifiers.addModifier(modifier);
        }

        return true;
    }

    /**
     * Removes {@code prefix} from the keyed {@code targets/} and
     * {@code phase/limb/} channels of one instance. With {@code formScope} the
     * limb weight of the part becomes the Form weight (the {@code self} target
     * weights have no meaning there and are dropped).
     */
    public static void rekey(ModifierKeyframeMaps maps, String instanceId, String prefix, boolean formScope)
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        String instancePrefix = ModifierKeyframePaths.instancePrefix(instanceId);
        List<String> paths = new ArrayList<>();

        maps.forEachPath((path) ->
        {
            if (path.startsWith(instancePrefix))
            {
                paths.add(path);
            }
        });

        Map<String, String> renames = new HashMap<>();
        List<String> remove = new ArrayList<>();

        for (String path : paths)
        {
            if (ModifierKeyframePaths.isTargetPath(path))
            {
                String id = ModifierKeyframePaths.extractTargetLimbPath(path);

                if (!id.startsWith(prefix))
                {
                    continue;
                }

                String rest = id.substring(prefix.length());

                if (formScope)
                {
                    remove.add(path);
                }
                else
                {
                    renames.put(path, ModifierKeyframePaths.targetPath(instanceId, rest));
                }
            }
            else if (!ModifierKeyframePaths.perTargetParamOf(path).isEmpty()
                && ModifierKeyframePaths.isPerTargetLimbPath(path, ModifierKeyframePaths.perTargetParamOf(path)))
            {
                String param = ModifierKeyframePaths.perTargetParamOf(path);
                String id = ModifierKeyframePaths.extractPerTargetLimbId(path, param);

                if (id.startsWith(prefix))
                {
                    renames.put(path, ModifierKeyframePaths.perTargetLimbPath(
                        instanceId, param, id.substring(prefix.length())
                    ));
                }
            }
        }

        if (formScope)
        {
            String form = ModifierKeyframePaths.scopeFormPath(instanceId);
            String limb = ModifierKeyframePaths.scopeLimbPath(instanceId);

            if (nonEmpty(maps.get(limb)) && !nonEmpty(maps.get(form)))
            {
                remove.add(form);
                renames.put(limb, form);
            }
            else
            {
                remove.add(limb);
            }
        }

        maps.removeChannels(remove);
        maps.renameChannels(renames);
    }

    private static boolean nonEmpty(KeyframeChannel<?> channel)
    {
        return channel != null && !channel.isEmpty();
    }
}
