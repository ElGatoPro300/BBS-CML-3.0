package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMask;
import mchorse.bbs_mod.modifiers.model.ModifierTargetFilter;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Single entry point for expanded multi-track <em>column</em> invariants
 * (package {@code enabled} ↔ {@link IModifierType#getDopeTrackParams()}).
 *
 * <p>Call after any mutation that can desync parent/child ticks: insert, paste,
 * sink write, scale/spread/round/stack, or future bulk tick ops. Drag/nudge
 * keep using {@link ModifierKeyframeColumnSync} live paths; this class is the
 * repair/ensure facade those paths and bulk ops share.</p>
 */
public final class ModifierColumnInvariant
{
    private ModifierColumnInvariant()
    {
    }

    /**
     * After a visible dope/package key is inserted or written at {@code tick}
     * (ctrl+click, sink, stack clone, …).
     *
     * @param trackGroupCollapsed folded package uses the first dope param as
     *                            column anchor (seeds sibling dope + companions).
     */
    public static void afterParamWrite(
        ModifierKeyframeMaps maps,
        Modifier modifier,
        IModifierType type,
        String paramId,
        float tick,
        boolean trackGroupCollapsed,
        ModifierKeyframeContext context
    )
    {
        if (maps == null || modifier == null || paramId == null || paramId.isEmpty())
        {
            return;
        }

        if (paramId.startsWith("mask/")
            || paramId.startsWith("scope/")
            || paramId.startsWith("targets/")
            || paramId.startsWith("replay/"))
        {
            return;
        }

        String instanceId = modifier.instanceId.get();

        ModifierKeyframeColumnSync.ensureColumnOnInsert(
            maps, instanceId, modifier, type, paramId, tick, trackGroupCollapsed
        );

        if (context != null
            && ModifierKeyframeColumnSync.isColumnAnchorParam(type, paramId, trackGroupCollapsed))
        {
            ModifierKeyframeCompanionCopy.seedMissingAtTick(
                context,
                maps,
                instanceId,
                type,
                modifier.targetFilter,
                modifier.componentMask,
                tick
            );
        }
    }

    /**
     * After paste/duplicate of a visible dope key onto {@code destTick}.
     */
    public static void afterPaste(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        ModifierTargetFilter filter,
        ModifierComponentMask mask,
        Modifier modifier,
        String pastedParamId,
        float sourceTick,
        float destTick,
        boolean trackGroupCollapsed
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        ModifierKeyframeCompanionCopy.copyTick(
            context, maps, instanceId, type, filter, mask, sourceTick, destTick
        );

        if (modifier != null && pastedParamId != null && !pastedParamId.isEmpty())
        {
            afterParamWrite(
                maps, modifier, type, pastedParamId, destTick, trackGroupCollapsed, context
            );
        }

        repairInstance(maps, modifier, type);
    }

    /**
     * Reconcile package ↔ dope ticks for one modifier instance after bulk edits
     * (scale, spread, round, stack, or any future tick rewrite).
     *
     * <ul>
     *   <li>Every dope key tick gets a package parent.</li>
     *   <li>Package keys with no dope children are removed (no orphan parents).</li>
     * </ul>
     */
    public static void repairInstance(
        ModifierKeyframeMaps maps,
        Modifier modifier,
        IModifierType type
    )
    {
        if (maps == null || modifier == null)
        {
            return;
        }

        String instanceId = modifier.instanceId.get();

        if (instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        Set<Float> dopeTicks = collectDopeTicks(maps, instanceId, bank, type);

        for (Float tick : dopeTicks)
        {
            if (tick != null)
            {
                ModifierKeyframeColumnSync.ensureParentAt(maps, instanceId, modifier, tick);
            }
        }

        KeyframeChannel<?> packageChannel = maps.get(
            ModifierKeyframePaths.path(instanceId, bank, ModifierKeyframeColumnSync.PACKAGE_PARAM)
        );

        if (packageChannel == null || packageChannel.isEmpty())
        {
            return;
        }

        for (int i = packageChannel.getKeyframes().size() - 1; i >= 0; i--)
        {
            Keyframe<?> keyframe = packageChannel.getKeyframes().get(i);

            if (keyframe == null)
            {
                continue;
            }

            ModifierKeyframeColumnSync.removeOrphanParent(
                maps, instanceId, type, keyframe.getTick()
            );
        }
    }

    /**
     * Folded groups show only the compact track: give it a key at every column
     * tick, so a column whose compact key was deleted while expanded does not
     * vanish from the folded row. Seeds keep the curve (interpolated value).
     */
    public static void repairForFold(ModifierKeyframeMaps maps, Modifier modifier, IModifierType type)
    {
        if (maps == null || modifier == null)
        {
            return;
        }

        String instanceId = modifier.instanceId.get();
        String compact = ModifierKeyframeColumnSync.compactParam(type);

        if (instanceId == null || instanceId.isEmpty() || compact.isEmpty())
        {
            return;
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        for (Float tick : collectDopeTicks(maps, instanceId, bank, type))
        {
            if (tick != null)
            {
                ModifierKeyframeColumnSync.ensureKeyAt(maps, instanceId, modifier, compact, tick);
            }
        }
    }

    private static Set<Float> collectDopeTicks(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        IModifierType type
    )
    {
        Set<Float> ticks = new HashSet<>();
        List<String> dope = dopeParams(type);

        for (String paramId : dope)
        {
            KeyframeChannel<?> channel = maps.get(
                ModifierKeyframePaths.path(instanceId, bank, paramId)
            );

            if (channel == null || channel.isEmpty())
            {
                continue;
            }

            for (Keyframe<?> keyframe : channel.getKeyframes())
            {
                if (keyframe != null)
                {
                    ticks.add(keyframe.getTick());
                }
            }
        }

        return ticks;
    }

    private static List<String> dopeParams(IModifierType type)
    {
        if (type == null)
        {
            return List.of("amount", "speed");
        }

        List<String> dope = type.getDopeTrackParams();

        if (dope != null && !dope.isEmpty())
        {
            return dope;
        }

        return List.of("amount", "speed");
    }
}
