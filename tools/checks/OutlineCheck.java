import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.OutlineTarget;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.outline.OutlineModifier;
import mchorse.bbs_mod.modifiers.outline.OutlineModifierType;
import mchorse.bbs_mod.modifiers.outline.OutlinePart;
import mchorse.bbs_mod.modifiers.outline.OutlineStyle;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlineCubeLines;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.OverrideOp;
import mchorse.bbs_mod.modifiers.overrides.SetOp;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Checks the data of the Outline modifier: styles, the table that merges several modifiers, and the modifier itself. */
public class OutlineCheck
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

    private static OutlineStyle style(int color, float thickness)
    {
        return OutlineStyle.of(color, thickness, false, 1F, 1F);
    }

    public static void main(String[] args)
    {
        /* Styles */
        OutlineStyle clamped = OutlineStyle.of(0xFFFF0000, 99F, true, -3F, 100F);

        check(clamped.thickness() == OutlineStyle.MAX_THICKNESS && clamped.rainbowSpeed() == 0F && clamped.rainbowScale() == OutlineStyle.MAX_SCALE, "numbers are clamped to the range of the renderer");
        check(OutlineStyle.of(0xFFFFFFFF, Float.NaN, false, Float.POSITIVE_INFINITY, Float.NaN).thickness() == OutlineStyle.DEFAULT_THICKNESS, "a non-finite number falls back to its default");
        check(OutlineStyle.DEFAULT.isVisible() && !style(0x00FFFFFF, 2F).isVisible() && !style(0xFFFFFFFF, 0F).isVisible(), "a transparent or zero-thickness style draws nothing");

        check(((OutlineStyle.DEFAULT.withOpacity(0.5F).color() >>> 24) == 128 || (OutlineStyle.DEFAULT.withOpacity(0.5F).color() >>> 24) == 127) && !OutlineStyle.DEFAULT.withOpacity(0F).isVisible() && OutlineStyle.DEFAULT.withOpacity(1F).equals(OutlineStyle.DEFAULT) && (OutlineStyle.DEFAULT.withOpacity(0.5F).color() & 0xFFFFFF) == 0xFFFFFF, "an opacity scales only the alpha of the outline, and a hidden one draws nothing");

        /* Around the form or around every cube: 0 by default, the ends snap, and two styles that differ in it are not merged */
        OutlineStyle cubes = OutlineStyle.DEFAULT.withCubes(OutlineCubeLines.of(0.9999F, false, false));

        check(!OutlineStyle.DEFAULT.cubes().isVisible() && new OutlineModifier().perCube.get() == 0F && cubes.cubes().opacity() == 1F && OutlineStyle.DEFAULT.withCubes(OutlineCubeLines.of(Float.NaN, true, true)) == OutlineStyle.DEFAULT, "an outline goes around the form by default, and a value that is almost an end is that end");
        check(cubes.withOpacity(0.5F).cubes().equals(cubes.cubes()) && !cubes.equals(OutlineStyle.DEFAULT) && new OutlineModifierType().getAnimatableParams().contains("per_cube"), "a copy that fades keeps what the outline goes around, two styles that differ in it are two, and it is keyed");

        /* Table: every contribution draws; those that reach the same limb go into layers, each over the previous */
        OutlineStyle red = style(0xFFFF0000, 2F);
        OutlineStyle blue = style(0xFF0000FF, 4F);
        OutlineStyle green = style(0xFF00FF00, 1F);
        OutlineTable table = new OutlineTable();

        check(table.isEmpty() && !table.coversForm() && table.styleOf("limb/head") == null && table.layerCount() == 0 && table.layers(1F).isEmpty(), "an empty table outlines nothing");

        table.contribute(red, List.of("limb/head", "limb/arm"), false);
        table.contribute(blue, List.of("limb/leg"), false);

        check(table.limbs().equals(Set.of("limb/head", "limb/arm", "limb/leg")) && !table.coversForm() && table.layerCount() == 1, "modifiers that reach different limbs add and share one layer, one pass");
        check(table.styleOf("limb/head") == red && table.styleOf("limb/leg") == blue && table.styleOf("limb/torso") == null, "each limb has its style, the others are not outlined");

        table.contribute(green, List.of("limb/arm"), false);

        check(table.layerCount() == 2 && table.styleOf("limb/arm") == green && table.styleOf("limb/head") == red, "a modifier that reaches a limb that another one already has goes into a layer over it, and the one lower in the stack is the one on top");

        List<List<OutlinePart>> layered = table.layers(1F);

        check(layered.size() == 2 && layered.get(0).size() == 2 && layered.get(1).size() == 1, "the layers have their parts: the two styles of the first, the one over it");
        check(layered.get(0).get(0).style().equals(red) && layered.get(0).get(0).only().equals(Set.of("limb/head", "limb/arm")) && layered.get(0).get(1).only().equals(Set.of("limb/leg")) && layered.get(1).get(0).style().equals(green) && layered.get(1).get(0).only().equals(Set.of("limb/arm")) && !layered.get(1).get(0).covers(), "a limb part draws only its limbs, and the old style is still drawn under the new one");

        table.contribute(blue, List.of(), true);

        check(table.coversForm() && table.formStyle() == blue && table.layerCount() == 3 && table.styleOf("limb/head") == blue && table.styleOf("limb/torso") == blue, "a modifier with Form scope reaches every limb: it goes over everything before it and draws on top");
        check(table.layers(1F).get(2).size() == 1 && table.layers(1F).get(2).get(0).covers() && table.layers(1F).get(2).get(0).except() == null && table.layers(1F).get(2).get(0).reaches("limb/anything"), "the part of the form covers it, and the vanilla layers drawn inside it");

        /* The order of the stack is the order of the layers */
        OutlineTable swapped = new OutlineTable();

        swapped.contribute(blue, List.of(), true);
        swapped.contribute(red, List.of("limb/head"), false);

        check(swapped.layerCount() == 2 && swapped.layers(1F).get(0).get(0).covers() && swapped.layers(1F).get(1).get(0).style().equals(red) && swapped.styleOf("limb/head") == red && swapped.styleOf("limb/arm") == blue, "the form first and a limb after it: the limb is drawn over the form");

        /* Two modifiers with the same style on different limbs are one part */
        OutlineTable same = new OutlineTable();

        same.contribute(red, List.of("limb/head"), false);
        same.contribute(red, List.of("limb/arm"), false);

        check(same.layerCount() == 1 && same.layers(1F).get(0).size() == 1 && same.layers(1F).get(0).get(0).only().equals(Set.of("limb/head", "limb/arm")), "the same style on different limbs is one part of one layer");

        /* A Form-scope part keeps the modifier that made it: the body parts that the same modifier reaches share its contour */
        OutlineTable sourced = new OutlineTable();

        sourced.contribute(red, List.of(), true, RenderLayerReach.DEFAULT, RenderLayerSet.BASE, "modifier-1");

        check("modifier-1".equals(sourced.layers(1F).get(0).get(0).source()) && same.layers(1F).get(0).get(0).source() == null, "a part of the form keeps the id of its modifier and the limb parts have none");

        /* What contributes nothing, and what hides */
        OutlineTable hidden = new OutlineTable();

        hidden.contribute(style(0x00FFFFFF, 2F), List.of("limb/arm"), false);
        hidden.contribute(style(0xFFFFFFFF, 0F), List.of(), true);
        hidden.contribute(red, List.of(), false);
        hidden.contribute(null, List.of("limb/arm"), false);

        check(hidden.isEmpty(), "a style that draws nothing, or a limb scope that names no limb, does not change the table");

        hidden.contribute(red, List.of("limb/head"), false);

        check(hidden.layers(0F).isEmpty() && hidden.layers(1F).size() == 1, "a hidden opacity draws nothing, and a layer that shows nothing is left out");

        check(table.distinctStyles().equals(List.of(red, blue, green)) && table.targetsOf(blue).equals(List.of("limb/leg", OutlineTable.FORM)), "the different styles in the order they appear, with their targets");

        table.clear();

        check(table.isEmpty() && table.layerCount() == 0, "clear empties the table for the next frame");

        /* The modifier */
        OutlineModifierType type = new OutlineModifierType();
        OutlineModifier modifier = (OutlineModifier) type.create();

        check(type.getId().equals(modifier.getType()) && type.supportsScope(ModifierScope.FORM) && type.supportsScope(ModifierScope.LIMB) && !type.supportsScope(ModifierScope.REPLAY), "the type creates the modifier and supports form and limb scope");
        check(modifier.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F).equals(OutlineStyle.DEFAULT), "a new modifier has the style the old properties defaulted to");

        modifier.setColor(0x80FF0000);
        modifier.thickness.set(6F);
        modifier.rainbow.set(true);
        modifier.rainbowSpeed.set(3F);
        modifier.rainbowScale.set(2F);

        BaseType data = modifier.toData();
        OutlineModifier loaded = new OutlineModifier();

        loaded.fromData(data);

        OutlineStyle style = loaded.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F);

        check(style.thickness() == 6F && style.rainbow() && style.rainbowSpeed() == 3F && style.rainbowScale() == 2F && Math.abs((style.color() >>> 24) - 128) <= 1 && ((style.color() >> 16) & 255) == 255, "the parameters survive saving and loading");
        check(type.getAnimatableParams().contains("thickness") && type.getAnimatableParams().contains("color_a") && type.getAnimatableParams().contains("enabled"), "the numeric parameters can be keyed");

        /* What a modifier contributes by scope, for the form being drawn and for the one it is nested in */
        ModifierEnv env = new ModifierEnv(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, InstanceContext.ROOT);
        OutlineModifier byForm = new OutlineModifier();
        OutlineTable owned = new OutlineTable();
        OutlineTable nested = new OutlineTable();

        byForm.contributeOutline(new OutlineTarget(null, owned, ""), env);
        byForm.contributeOutline(new OutlineTarget(null, nested, "bp/3/"), env);

        check(owned.coversForm() && nested.coversForm(), "a form scope modifier outlines its own form and, by default, what hangs from it");
        byForm.targetFilter.includeBodyParts.set(false);
        OutlineTable excluded = new OutlineTable();
        byForm.contributeOutline(new OutlineTarget(null, excluded, "bp/3/"), env);
        check(excluded.isEmpty(), "without Include body parts, what hangs from the form follows the group of the owner");
        byForm.targetFilter.includeBodyParts.set(true);

        OutlineModifier byLimb = new OutlineModifier();
        OutlineTable limbs = new OutlineTable();
        OutlineTable inside = new OutlineTable();

        byLimb.targetFilter.scope.set(ModifierScope.LIMB.id);
        byLimb.targetFilter.targets.set(new HashSet<>(List.of("limb/head", "bp/3/limb/arm", "bp/3/bp/5/limb/hand")));
        byLimb.contributeOutline(new OutlineTarget(null, limbs, ""), env);
        byLimb.contributeOutline(new OutlineTarget(null, inside, "bp/3/"), env);

        check(limbs.limbs().equals(Set.of("limb/head")) && !limbs.coversForm(), "a limb scope modifier reaches the limbs of the form it is asked for");
        check(inside.limbs().equals(Set.of("limb/arm")), "in a nested form only its own limbs count, relative to the form, not the ones of the forms below it");

        byLimb.targetFilter.targets.set(new HashSet<>(List.of("self")));

        OutlineTable whole = new OutlineTable();

        byLimb.contributeOutline(new OutlineTarget(null, whole, ""), env);

        check(whole.coversForm(), "the base transform of a form (self) outlines the whole form");

        byForm.muted.set(true);

        OutlineTable muted = new OutlineTable();

        byForm.contributeOutline(new OutlineTarget(null, muted, ""), env);

        check(muted.isEmpty(), "a muted modifier contributes nothing");

        /* Variables rules: they reach the parameters and the limb set of the modifier, and only of that modifier */
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        ModifierOverrides rules = new ModifierOverrides();
        OutlineModifier ruled = new OutlineModifier();
        OutlineModifier other = new OutlineModifier();
        ModifierEnv film = new ModifierEnv(0F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT);

        maps.setEvaluationOverrides(rules);
        ruled.targetFilter.scope.set(ModifierScope.LIMB.id);
        ruled.targetFilter.targets.set(new HashSet<>(List.of("limb/head")));
        other.targetFilter.scope.set(ModifierScope.LIMB.id);
        other.targetFilter.targets.set(new HashSet<>(List.of("limb/head")));

        String ruledId = ruled.instanceId.get();

        rules.add(ruledId, "thickness", OverrideOp.SET, 9D);
        rules.add(ruledId, "color_r", OverrideOp.SET, 0D);

        OutlineStyle driven = ruled.style(ModifierKeyframeContext.FILM_REPLAY, maps, 0F);

        check(driven.thickness() == 9F && ((driven.color() >> 16) & 255) == 0, "a rule drives the thickness and a color channel of the modifier");
        check(other.style(ModifierKeyframeContext.FILM_REPLAY, maps, 0F).equals(OutlineStyle.DEFAULT), "a rule on one modifier does not touch another");

        rules.addSet(ruledId, "targets", SetOp.ADD, Set.of("limb/arm"));

        OutlineTable fromRules = new OutlineTable();

        ruled.contributeOutline(new OutlineTarget(null, fromRules, ""), film);

        check(fromRules.limbs().equals(Set.of("limb/head", "limb/arm")), "a rule brings a limb into the outline");

        rules.addSet(ruledId, "targets", SetOp.REMOVE, Set.of("limb/head"));

        OutlineTable removed = new OutlineTable();

        ruled.contributeOutline(new OutlineTarget(null, removed, ""), film);

        check(removed.limbs().equals(Set.of("limb/arm")), "a rule takes a limb out of the outline");

        rules.add(ruledId, "enabled", OverrideOp.SET, 0D);

        OutlineTable off = new OutlineTable();

        ruled.contributeOutline(new OutlineTarget(null, off, ""), film);

        check(off.isEmpty(), "a rule can switch the modifier off");

        OutlineTable unruled = new OutlineTable();

        other.contributeOutline(new OutlineTarget(null, unruled, ""), film);

        check(unruled.limbs().equals(Set.of("limb/head")), "the stored limbs are used when no rule touches them");

        /* The clock of the rainbow is the one of the modifier, in ticks, and only a style with a rainbow carries it */
        OutlineStyle moving = OutlineStyle.of(0xFFFFFFFF, 2F, true, 1F, 1F, 40F);

        check(moving.tick() == 40F && !moving.equals(OutlineStyle.of(0xFFFFFFFF, 2F, true, 1F, 1F, 0F)) && moving.withOpacity(0.5F).tick() == 40F, "a style with a rainbow carries the tick of the modifier, and keeps it when it fades");
        check(OutlineStyle.of(0xFFFFFFFF, 2F, false, 1F, 1F, 40F).equals(OutlineStyle.DEFAULT) && OutlineStyle.of(0xFFFFFFFF, 2F, true, 1F, 1F, Float.NaN).tick() == 0F, "without a rainbow the tick is 0, so two styles that look the same are equal, and a non-finite tick is 0");

        OutlineStyle wall = OutlineStyle.of(0xFFFFFFFF, 2F, true, 1F, 1F, 40F, false);

        check(!wall.deterministic() && wall.tick() == 0F && OutlineStyle.DEFAULT.deterministic() && moving.deterministic() && !wall.withOpacity(0.5F).deterministic(), "a rainbow on the wall clock carries no tick, the clock of the frame is the default, and fading keeps the choice");
        check(OutlineStyle.of(0xFFFFFFFF, 2F, false, 1F, 1F, 40F, false).equals(OutlineStyle.DEFAULT), "without a rainbow the choice of clock does not count, so two styles that look the same are equal");

        OutlineModifier timed = new OutlineModifier();

        timed.rainbow.set(true);

        check(timed.deterministic.get() && timed.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 40F).deterministic(), "a new modifier runs its rainbow on the clock of the frame");

        timed.deterministic.set(false);

        check(!timed.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 40F).deterministic() && timed.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 40F).tick() == 0F, "with the option off the style is on the wall clock and carries no tick");

        timed.deterministic.set(true);

        check(timed.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 40F).tick() == 40F && new OutlineModifier().style(ModifierKeyframeContext.FORM_DEFAULTS, null, 40F).tick() == 0F, "the style of a modifier takes the tick it is asked for, only with a rainbow");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("OutlineCheck OK");
    }
}
