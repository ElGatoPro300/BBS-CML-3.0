import mchorse.bbs_mod.effects.glint.render.GlintElementViews;
import mchorse.bbs_mod.modifiers.color.ColorMaskModifier;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorTable;
import mchorse.bbs_mod.modifiers.color.ColorTintModifier;
import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.GlintTarget;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.OutlineGeometryTarget;
import mchorse.bbs_mod.modifiers.glint.GlintModifier;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * RL2 of the Render layers blueprint: the effect tables carry the render layers of their modifier and give the view of an
 * element ({@code forElement}), a mask that does not reach an element stops restricting there, and the shell of an
 * Outline (Geometry) carries its membership. Nothing here draws.
 */
public class RenderLayersCheck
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

    public static void main(String[] args)
    {
        RenderLayerSet base = RenderLayerSet.BASE;
        RenderLayerSet shell = RenderLayerSet.of(1);
        ModifierEnv env = new ModifierEnv(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, InstanceContext.ROOT);

        /* Colour: a default tint reaches only the base, one in {0,1} both, one in {1} only the shell */
        ColorTintModifier plain = tint("a", 1F);
        ColorTintModifier both = tint("b", 0.5F);
        ColorTintModifier onlyShell = tint("c", 0.25F);

        both.renderLayers.included.set(RenderLayerSet.of(0, 1));
        onlyShell.renderLayers.included.set(shell);

        ColorTable table = new ColorTable();
        ColorTarget target = new ColorTarget(null, table, "");

        plain.contributeColor(target, env);
        both.contributeColor(target, env);
        onlyShell.contributeColor(target, env);

        ColorPassPlan plan = table.plan();

        check(plan.steps().size() == 3, "three tints in the plan");
        check(plan.forElement(base).steps().size() == 2 && plan.forElement(shell).steps().size() == 2, "each element gets the tints that reach it");
        check(plan.forElement(base).steps().get(0).a() == 1F && plan.forElement(base).steps().get(1).a() == 0.5F, "the steps keep their order and their values");

        ColorTintModifier alone = tint("d", 1F);
        ColorTable aloneTable = new ColorTable();

        alone.contributeColor(new ColorTarget(null, aloneTable, ""), env);

        ColorPassPlan alonePlan = aloneTable.plan();

        check(alonePlan.forElement(base) == alonePlan, "a plan that every step reaches is returned as it is (nothing is allocated for the default)");
        check(alonePlan.forElement(shell).isEmpty(), "a plan no step reaches is empty");
        check(plan.forElement(RenderLayerSet.of(0, 1)).steps().size() == 3, "an element in {0,1} is reached by the three");

        /* Excluded: the exclusion wins per element */
        ColorTintModifier excluding = tint("e", 1F);

        excluding.renderLayers.included.set(RenderLayerSet.of(0, 1));
        excluding.renderLayers.excluded.set(base);

        ColorTable excludingTable = new ColorTable();

        excluding.contributeColor(new ColorTarget(null, excludingTable, ""), env);

        check(excludingTable.plan().forElement(base).isEmpty() && !excludingTable.plan().forElement(shell).isEmpty(), "an excluded 0 leaves the base out and keeps the shell");
        check(excludingTable.plan().forElement(RenderLayerSet.of(0, 1)).isEmpty(), "an element in {0,1} is out when 0 is excluded");

        /* Masks: where a mask does not reach, the effect is drawn in full */
        ColorTintModifier masked = tint("m", 1F);
        ColorMaskModifier mask = new ColorMaskModifier();

        masked.renderLayers.included.set(RenderLayerSet.of(0, 1));
        mask.instanceId.set("mask");
        mask.colorTargets.set(Set.of("m"));
        mask.renderLayers.included.set(shell);

        ColorTable maskTable = new ColorTable();
        ColorTarget maskTarget = new ColorTarget(null, maskTable, "");

        masked.contributeColor(maskTarget, env);
        mask.contributeColor(maskTarget, env);

        ColorPassPlan maskPlan = maskTable.plan();

        check(maskPlan.steps().get(0).masks().size() == 1 && maskPlan.steps().get(0).maskReaches().size() == 1, "the step keeps one reach per mask");
        check(maskPlan.forElement(shell).steps().get(0).masks().size() == 1, "the mask restricts the effect on the element it reaches");
        check(maskPlan.forElement(base).steps().size() == 1 && maskPlan.forElement(base).steps().get(0).masks().isEmpty(), "on an element the mask does not reach the effect is drawn in full, not cancelled");

        /* A copy of a step for a limb keeps the reach and the mask reaches */
        ColorPassPlan.Step limbCopy = maskPlan.steps().get(0).on("limb/head");

        check(limbCopy.reach().equals(maskPlan.steps().get(0).reach()) && limbCopy.maskReaches().equals(maskPlan.steps().get(0).maskReaches()), "Step#on keeps the reach");

        /* Glint */
        GlintModifier glintBase = new GlintModifier();
        GlintModifier glintShell = new GlintModifier();

        glintShell.renderLayers.included.set(shell);

        GlintTable glint = new GlintTable();
        GlintTarget glintTarget = new GlintTarget(null, glint, "");

        glintBase.contributeGlint(glintTarget, env);
        glintShell.contributeGlint(glintTarget, env);

        check(glint.size() == 2, "two glint layers");
        check(glint.forElement(base).size() == 1 && glint.forElement(shell).size() == 1 && glint.forElement(RenderLayerSet.of(0, 1)).size() == 2, "each element gets the glints that reach it");
        check(glint.forElement(base).layers().get(0).reach().isDefault(), "the layer keeps its reach");
        check(glint.forLimb("limb/head").layers().size() == 2 && !glint.forLimb("limb/head").layers().get(1).reach().isDefault(), "forLimb keeps the reach of the layers");

        GlintTable onlyBase = new GlintTable();

        glintBase.contributeGlint(new GlintTarget(null, onlyBase, ""), env);

        check(onlyBase.forElement(base) == onlyBase, "a glint table that every layer reaches is returned as it is");

        glint.delayFrom(0, 1F);

        check(!glint.layers().get(1).reach().isDefault(), "delayFrom keeps the reach");

        /* Outline (Geometry): the shell carries the included layers of its modifier */
        OutlineGeometryModifier ring = new OutlineGeometryModifier();
        OutlineGeometryModifier ringTwo = new OutlineGeometryModifier();

        ring.renderLayers.included.set(shell);

        OutlineGeometryTable shells = new OutlineGeometryTable();
        OutlineGeometryTarget shellTarget = new OutlineGeometryTarget(null, shells, "");

        ring.contributeOutlineGeometry(shellTarget, env);
        ringTwo.contributeOutlineGeometry(shellTarget, env);

        List<OutlineGeometryLayer> layers = shells.formLayers();

        check(layers.size() == 2 && layers.get(0).membership().equals(shell) && layers.get(1).membership().equals(base), "each shell carries the included layers of its modifier (a new one is in {0})");
        check(shells.withExtraGlow(1F, 1F, 0).formLayers().get(0).membership().equals(shell), "withExtraGlow keeps the membership");

        /* RL4: the views of the glints per element (the base form and the groups of shells) */
        OutlineGeometryTable twoShells = new OutlineGeometryTable();
        OutlineGeometryModifier outer = new OutlineGeometryModifier();
        OutlineGeometryModifier inner = new OutlineGeometryModifier();

        inner.renderLayers.included.set(shell);

        inner.contributeOutlineGeometry(new OutlineGeometryTarget(null, twoShells, ""), env);
        outer.contributeOutlineGeometry(new OutlineGeometryTarget(null, twoShells, ""), env);

        List<OutlineGeometryLayer> ordered = twoShells.formLayers();

        check(twoShells.memberships().equals(List.of(shell, base)), "the groups of shells are the distinct memberships in stack order");
        check(twoShells.stylesOf(shell).test(ordered.get(0).style()) && !twoShells.stylesOf(shell).test(ordered.get(1).style()), "the filter of a group accepts only the shells of that group");
        check(ordered.get(1).inflate() > ordered.get(0).inflate(), "filtering a group does not move the shells (the inflate still counts the others)");

        GlintTable split = new GlintTable();

        glintBase.contributeGlint(new GlintTarget(null, split, ""), env);
        glintShell.contributeGlint(new GlintTarget(null, split, ""), env);

        GlintElementViews splitViews = GlintElementViews.of(split, twoShells);
        List<Integer> sizes = new ArrayList<>();

        splitViews.eachShellGroup((view, only) -> sizes.add(view.size()));

        check(!splitViews.isWhole() && splitViews.base().size() == 1, "a glint that does not reach everything splits the draw: the base has its own view");
        check(sizes.equals(List.of(1, 1)), "each group of shells gets the glints that reach it");

        GlintTable wide = new GlintTable();
        GlintModifier everywhere = new GlintModifier();

        everywhere.renderLayers.included.set(RenderLayerSet.of(0, 1));
        everywhere.contributeGlint(new GlintTarget(null, wide, ""), env);

        GlintElementViews wideViews = GlintElementViews.of(wide, twoShells);
        List<Object> calls = new ArrayList<>();

        wideViews.eachShellGroup((view, only) -> calls.add(only));

        check(wideViews.isWhole() && calls.size() == 1 && calls.get(0) == null, "a glint in {0,1} reaches the base and both groups: one pass, the whole table, no filter");
        check(GlintElementViews.of(null, twoShells).base() == null && GlintElementViews.of(wide, null).isWhole(), "no glints, or no shells, are handled");
        check(GlintElementViews.both(null, null) == null, "no filter and no filter is no filter");

        if (failures > 0)
        {
            System.out.println("RenderLayersCheck FAILED (" + failures + ")");
            System.exit(1);
        }

        System.out.println("RenderLayersCheck OK");
    }

    private static ColorTintModifier tint(String id, float red)
    {
        ColorTintModifier modifier = new ColorTintModifier();

        modifier.instanceId.set(id);
        modifier.colorR.set(red);
        modifier.mode.set("add");

        return modifier;
    }
}
