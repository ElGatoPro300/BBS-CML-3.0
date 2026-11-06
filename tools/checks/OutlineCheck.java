import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.OutlineTarget;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.OverrideOp;
import mchorse.bbs_mod.modifiers.overrides.SetOp;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.outline.OutlineModifier;
import mchorse.bbs_mod.modifiers.outline.OutlineModifierType;
import mchorse.bbs_mod.modifiers.outline.OutlineStyle;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;

import java.util.List;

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

        /* Table: masks add, the last style per limb wins, a form modifier touches every limb */
        OutlineStyle red = style(0xFFFF0000, 2F);
        OutlineStyle blue = style(0xFF0000FF, 4F);
        OutlineStyle green = style(0xFF00FF00, 1F);
        OutlineTable table = new OutlineTable();

        check(table.isEmpty() && !table.coversForm() && table.styleOf("limb/head") == null, "an empty table outlines nothing");

        table.contribute(red, List.of("limb/head", "limb/arm"), false);
        table.contribute(blue, List.of("limb/leg"), false);

        check(table.limbs().equals(java.util.Set.of("limb/head", "limb/arm", "limb/leg")) && !table.coversForm(), "the masks of two limb modifiers add");
        check(table.styleOf("limb/head") == red && table.styleOf("limb/leg") == blue && table.styleOf("limb/torso") == null, "each limb keeps its style, the others are not outlined");

        table.contribute(green, List.of("limb/arm"), false);

        check(table.styleOf("limb/arm") == green && table.styleOf("limb/head") == red, "the last modifier that touches a limb decides its style");

        table.contribute(blue, List.of(), true);

        check(table.coversForm() && table.limbs().isEmpty() && table.styleOf("limb/head") == blue && table.formStyle() == blue, "a form modifier touches every limb and replaces what came before");

        table.contribute(red, List.of("limb/head"), false);

        check(table.styleOf("limb/head") == red && table.styleOf("limb/arm") == blue, "a later limb modifier overrides one limb of the form style");

        table.contribute(style(0x00FFFFFF, 2F), List.of("limb/arm"), false);
        table.contribute(style(0xFFFFFFFF, 0F), List.of(), true);

        check(table.styleOf("limb/arm") == blue && table.formStyle() == blue, "a style that draws nothing does not change the table");

        check(table.distinctStyles().equals(List.of(blue, red)) && table.targetsOf(blue).equals(List.of(OutlineTable.FORM)), "one group per distinct style, with the targets of each");

        /* The parts the renderer draws */
        OutlineTable layered = new OutlineTable();

        layered.contribute(red, List.of(), true);
        layered.contribute(blue, List.of("limb/arm"), false);

        List<mchorse.bbs_mod.modifiers.outline.OutlinePart> parts = layered.parts(1F);

        check(parts.size() == 2 && parts.get(0).covers() && parts.get(0).except().equals(java.util.Set.of("limb/arm")) && !parts.get(0).reaches("limb/arm") && parts.get(0).reaches("limb/head"), "the style of the form draws everything except the limbs that have their own");
        check(!parts.get(1).covers() && parts.get(1).only().equals(java.util.Set.of("limb/arm")) && parts.get(1).reaches("limb/arm") && !parts.get(1).reaches("limb/head"), "a limb style draws only its limbs");

        OutlineTable same = new OutlineTable();

        same.contribute(red, List.of(), true);
        same.contribute(red, List.of("limb/arm"), false);

        check(same.parts(1F).size() == 1 && same.parts(1F).get(0).except() == null, "a limb with the same style as the form is not left out");

        OutlineTable onlyLimbs = new OutlineTable();

        onlyLimbs.contribute(red, List.of("limb/head"), false);

        check(onlyLimbs.parts(1F).size() == 1 && !onlyLimbs.parts(1F).get(0).covers() && onlyLimbs.parts(0F).isEmpty(), "limbs without the form are not drawn with the layers, and a hidden opacity draws nothing");

        table.clear();

        check(table.isEmpty(), "clear empties the table for the next frame");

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

        check(owned.coversForm() && nested.isEmpty(), "a form scope modifier outlines its own form, and what hangs from it follows the group of the owner");

        OutlineModifier byLimb = new OutlineModifier();
        OutlineTable limbs = new OutlineTable();
        OutlineTable inside = new OutlineTable();

        byLimb.targetFilter.scope.set(ModifierScope.LIMB.id);
        byLimb.targetFilter.targets.set(new java.util.HashSet<>(List.of("limb/head", "bp/3/limb/arm", "bp/3/bp/5/limb/hand")));
        byLimb.contributeOutline(new OutlineTarget(null, limbs, ""), env);
        byLimb.contributeOutline(new OutlineTarget(null, inside, "bp/3/"), env);

        check(limbs.limbs().equals(java.util.Set.of("limb/head")) && !limbs.coversForm(), "a limb scope modifier reaches the limbs of the form it is asked for");
        check(inside.limbs().equals(java.util.Set.of("limb/arm")), "in a nested form only its own limbs count, relative to the form, not the ones of the forms below it");

        byLimb.targetFilter.targets.set(new java.util.HashSet<>(List.of("self")));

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
        ruled.targetFilter.targets.set(new java.util.HashSet<>(List.of("limb/head")));
        other.targetFilter.scope.set(ModifierScope.LIMB.id);
        other.targetFilter.targets.set(new java.util.HashSet<>(List.of("limb/head")));

        String ruledId = ruled.instanceId.get();

        rules.add(ruledId, "thickness", OverrideOp.SET, 9D);
        rules.add(ruledId, "color_r", OverrideOp.SET, 0D);

        OutlineStyle driven = ruled.style(ModifierKeyframeContext.FILM_REPLAY, maps, 0F);

        check(driven.thickness() == 9F && ((driven.color() >> 16) & 255) == 0, "a rule drives the thickness and a color channel of the modifier");
        check(other.style(ModifierKeyframeContext.FILM_REPLAY, maps, 0F).equals(OutlineStyle.DEFAULT), "a rule on one modifier does not touch another");

        rules.addSet(ruledId, "targets", SetOp.ADD, java.util.Set.of("limb/arm"));

        OutlineTable fromRules = new OutlineTable();

        ruled.contributeOutline(new OutlineTarget(null, fromRules, ""), film);

        check(fromRules.limbs().equals(java.util.Set.of("limb/head", "limb/arm")), "a rule brings a limb into the outline");

        rules.addSet(ruledId, "targets", SetOp.REMOVE, java.util.Set.of("limb/head"));

        OutlineTable removed = new OutlineTable();

        ruled.contributeOutline(new OutlineTarget(null, removed, ""), film);

        check(removed.limbs().equals(java.util.Set.of("limb/arm")), "a rule takes a limb out of the outline");

        rules.add(ruledId, "enabled", OverrideOp.SET, 0D);

        OutlineTable off = new OutlineTable();

        ruled.contributeOutline(new OutlineTarget(null, off, ""), film);

        check(off.isEmpty(), "a rule can switch the modifier off");

        OutlineTable unruled = new OutlineTable();

        other.contributeOutline(new OutlineTarget(null, unruled, ""), film);

        check(unruled.limbs().equals(java.util.Set.of("limb/head")), "the stored limbs are used when no rule touches them");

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
