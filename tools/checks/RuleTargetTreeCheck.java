import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.instances.BindingVariableId;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsVariables;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformChannels;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformModifier;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleTargets;
import mchorse.bbs_mod.modifiers.types.variables.RuleTargetNode;
import mchorse.bbs_mod.modifiers.types.variables.RuleTargetTree;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Checks the tree of targets a rule picks from: one group per modifier of the host in stack order (the Variables modifier has
 * none), its parameters and variables as leaves, the limbs of the modifiers that have a family of them (built only when the group
 * is opened) and what a leaf writes. Everything {@link ModifierRuleTargets} lists is in the tree, and nothing else.
 */
public class RuleTargetTreeCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static void leaves(RuleTargetNode node, List<RuleTargetNode> out)
    {
        if (!node.isGroup())
        {
            out.add(node);

            return;
        }

        for (RuleTargetNode child : node.children())
        {
            leaves(child, out);
        }
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "rule-target-tree-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        TrailModifier trail = new TrailModifier();
        OverlayTransformModifier overlay = new OverlayTransformModifier();
        ShakeModifier shake = new ShakeModifier();
        VariablesModifier variables = new VariablesModifier();
        List<Modifier> host = List.of(trail, variables, overlay, shake);
        List<String> bones = List.of("head", "arm");
        List<String> written = new ArrayList<>();
        int[] lazy = {0};

        RuleTargetTree.Picks picks = new RuleTargetTree.Picks()
        {
            @Override
            public void target(ModifierRuleTargets.Target target)
            {
                written.add("target:" + target.modifierId() + ":" + target.paramId());
            }

            @Override
            public void limb(Modifier modifier, String bone, ExposedVariable param)
            {
                written.add("limb:" + modifier.instanceId.get() + ":" + bone + ":" + param.id());
            }

            @Override
            public void binding(Modifier modifier, BindingVariableId id)
            {
                written.add("binding:" + id.id());
            }
        };

        List<RuleTargetNode> roots = RuleTargetTree.build(host, bones, picks);

        /* One group per modifier with targets, in stack order; the Variables modifier has none */
        check(roots.size() == 3, "three modifiers have targets (" + roots.size() + ")");
        check(roots.get(0).id().equals(trail.instanceId.get()) && roots.get(1).id().equals(overlay.instanceId.get()) && roots.get(2).id().equals(shake.instanceId.get()),
            "the groups follow the stack order and leave out the Variables modifier");

        /* The Transform Overlay: every parameter, the envelope, enabled, the limbs set and the time (a rule target of every modifier that reads its own keys), and no limbs group (it has no family) */
        RuleTargetNode overlayRoot = roots.get(1);
        Set<String> params = new HashSet<>();
        boolean groupInside = false;

        for (RuleTargetNode child : overlayRoot.children())
        {
            groupInside |= child.isGroup();
            params.add(child.id().substring(child.id().indexOf('/') + 1));
        }

        check(!groupInside, "the Transform Overlay has no nested group");
        check(params.containsAll(OverlayTransformChannels.ALL) && params.containsAll(List.of("envelope", "enabled", "targets", "time")), "all the parameters of the Transform Overlay are targets, and its time");
        check(overlayRoot.children().size() == OverlayTransformChannels.ALL.size() + 4, "and nothing more (" + overlayRoot.children().size() + ")");

        overlayRoot.children().get(1).pick();
        check(written.size() == 1 && written.get(0).equals("target:" + overlay.instanceId.get() + ":translate_y"), "picking a leaf writes its target (" + written + ")");

        /* The limbs of the Trail: a group per bone with a leaf per channel; the Shake has one channel, so a leaf per bone */
        RuleTargetNode trailLimbs = null;
        RuleTargetNode shakeLimbs = null;

        for (RuleTargetNode child : roots.get(0).children())
        {
            if (child.isGroup())
            {
                trailLimbs = child;
            }
        }

        for (RuleTargetNode child : roots.get(2).children())
        {
            if (child.isGroup())
            {
                shakeLimbs = child;
            }
        }

        check(trailLimbs != null && trailLimbs.children().size() == bones.size() && trailLimbs.children().get(0).isGroup(), "the Trail lists its bones as groups");

        List<RuleTargetNode> channels = new ArrayList<>();

        leaves(trailLimbs.children().get(0), channels);
        check(channels.size() == 9, "each bone of the Trail has its nine channels (" + channels.size() + ")");

        written.clear();
        channels.get(2).pick();
        check(written.size() == 1 && written.get(0).startsWith("limb:" + trail.instanceId.get() + ":head:"), "a channel writes its bone and parameter (" + written + ")");
        check(shakeLimbs != null && shakeLimbs.children().size() == bones.size() && !shakeLimbs.children().get(0).isGroup(), "a family with one parameter lists a leaf per bone");

        /* Without bones there are no limbs groups */
        List<RuleTargetNode> bare = RuleTargetTree.build(host, List.of(), picks);
        boolean anyLimbs = false;

        for (RuleTargetNode root : bare)
        {
            for (RuleTargetNode child : root.children())
            {
                anyLimbs |= child.isGroup();
            }
        }

        check(!anyLimbs, "a host without bones lists no limbs");

        /* Everything the list has is in the tree, once */
        Set<String> expected = new HashSet<>();
        Set<String> found = new HashSet<>();

        for (ModifierRuleTargets.Target target : ModifierRuleTargets.list(host))
        {
            expected.add(target.modifierId() + "/" + target.paramId());
        }

        for (RuleTargetNode root : roots)
        {
            for (RuleTargetNode child : root.children())
            {
                if (!child.isGroup())
                {
                    check(found.add(child.id()), "a target is listed once: " + child.id());
                }
            }
        }

        check(found.equals(expected), "the tree holds exactly the targets that are listed (" + found.size() + " of " + expected.size() + ")");

        /* The Action Overlay: its family has the action slots of the form for members, not its bones */
        OverlayActionsModifier actions = new OverlayActionsModifier();
        List<Modifier> actionHost = List.of(actions, variables);
        List<String> slots = List.of("idle", "walking");
        List<RuleTargetNode> actionRoots = RuleTargetTree.build(actionHost, bones, slots, picks);
        RuleTargetNode slotGroup = null;

        for (RuleTargetNode child : actionRoots.get(0).children())
        {
            if (child.isGroup())
            {
                slotGroup = child;
            }
        }

        check(slotGroup != null && slotGroup.children().size() == slots.size(), "the Action Overlay lists its slots, not the bones of the form");
        check(slotGroup != null && slotGroup.children().get(0).isGroup() && slotGroup.children().get(0).children().size() == OverlayActionsVariables.FIELDS.size(),
            "each slot has a leaf per field (" + (slotGroup == null ? 0 : slotGroup.children().get(0).children().size()) + ")");

        written.clear();

        if (slotGroup != null)
        {
            slotGroup.children().get(1).children().get(1).pick();
        }

        check(written.size() == 1 && written.get(0).equals("limb:" + actions.instanceId.get() + ":walking:speed"), "a field writes its slot and parameter (" + written + ")");
        check(RuleTargetTree.build(actionHost, bones, List.of(), picks).get(0).children().stream().noneMatch(RuleTargetNode::isGroup), "without slots the Action Overlay lists no group");
        check(ModifierRuleTargets.isLimbTarget(actionHost, actions.instanceId.get(), "limb.walking.speed", bones, slots), "a field of a slot the form has is a valid target");
        check(!ModifierRuleTargets.isLimbTarget(actionHost, actions.instanceId.get(), "limb.swipe.speed", bones, slots), "a slot the form does not have is not");
        check(!ModifierRuleTargets.isLimbTarget(actionHost, actions.instanceId.get(), "limb.head.speed", bones, slots), "a bone is not a slot of the Action Overlay");
        check(ModifierRuleTargets.isLimbTarget(host, trail.instanceId.get(), "limb.head.transform.translate_x", bones, slots), "the bones still are the members of the other families");

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("RuleTargetTreeCheck ok");
    }
}
