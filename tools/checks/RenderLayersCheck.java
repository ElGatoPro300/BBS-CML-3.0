import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.glint.render.GlintElementViews;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellGroupPasses;
import mchorse.bbs_mod.modifiers.color.ColorAlphaModifier;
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
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.outline.OutlinePart;
import mchorse.bbs_mod.modifiers.outline.OutlineScreenGradient;
import mchorse.bbs_mod.modifiers.outline.OutlineStyle;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlineCubeLines;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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

        /* Included only in the layer of the shell: the base is out, the shell and an element in {0,1} are reached */
        ColorTintModifier shellOnly = tint("e", 1F);

        shellOnly.renderLayers.included.set(shell);

        ColorTable shellOnlyTable = new ColorTable();

        shellOnly.contributeColor(new ColorTarget(null, shellOnlyTable, ""), env);

        check(shellOnlyTable.plan().forElement(base).isEmpty() && !shellOnlyTable.plan().forElement(shell).isEmpty(), "a tint in {1} leaves the base out and keeps the shell");
        check(!shellOnlyTable.plan().forElement(RenderLayerSet.of(0, 1)).isEmpty(), "an element in {0,1} is reached through 1");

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

        /* RL5/RL6: the plans of the body and of each group of shells, and the opacity of each */
        ColorTintModifier tintBase = tint("t0", 1F);
        ColorTintModifier tintShell = tint("t1", 0.5F);
        ColorTintModifier tintBoth = tint("t2", 0.25F);

        tintShell.renderLayers.included.set(shell);
        tintBoth.renderLayers.included.set(RenderLayerSet.of(0, 1));

        ColorPassPlan tintBasePlan = onePlan(tintBase, env);
        ColorPassPlan tintShellPlan = onePlan(tintShell, env);
        ColorPassPlan tintBothPlan = onePlan(tintBoth, env);

        ColorElementPlans defaultPlans = ColorElementPlans.of(tintBasePlan, null, twoShells, 1F, 1F, null);
        ColorElementPlans splitPlans = ColorElementPlans.of(tintShellPlan, null, twoShells, 1F, 1F, null);
        ColorElementPlans bothPlans = ColorElementPlans.of(tintBothPlan, null, twoShells, 1F, 1F, null);

        check(!defaultPlans.isWhole() && defaultPlans.body().steps().size() == 1 && defaultPlans.groups().size() == 2, "a tint in {0}: the body has it and the groups of shells ({1} and {0}) differ, so the plans split");
        check(defaultPlans.groups().get(0).plan().isEmpty() && defaultPlans.groups().get(1).plan().steps().size() == 1, "each group has its own plan: the one in {1} has none, the one in {0} has the tint");
        check(!splitPlans.isWhole() && splitPlans.body().isEmpty() && splitPlans.groups().get(0).plan().steps().size() == 1 && splitPlans.groups().get(1).plan().isEmpty(), "a tint in {1}: the body and the shells in {0} have none, the shells in {1} have it");
        check(bothPlans.isWhole() && bothPlans.body().steps().size() == 1, "a tint in {0,1} reaches the body and every group: the plans are whole");
        check(ColorElementPlans.of(tintBasePlan, null, null, 1F, 1F, null).isWhole(), "with no shells the body plan is the only one");
        check(ColorElementPlans.of(tintBasePlan, null, null, 1F, 1F, null).body().steps().size() == 1 && ColorElementPlans.of(tintShellPlan, null, null, 1F, 1F, null).body().isEmpty(), "with no shells a tint in {1} still does not reach the body");

        ColorAlphaModifier fade = new ColorAlphaModifier();

        fade.alpha.set(0.5F);
        fade.renderLayers.included.set(shell);

        ColorPassPlan fadePlan = alphaPlan(fade, env);
        ColorElementPlans faded = ColorElementPlans.of(fadePlan, null, twoShells, 0.8F, 0.8F, null);

        check(near(faded.groups().get(0).opacity(), 0.4F) && near(faded.groups().get(1).opacity(), 0.8F) && !faded.isWhole(), "an alpha in {1} fades only the shells of {1} (0.8 x 0.5); the shells in {0} keep the opacity of the form");
        check(near(faded.lowestShellOpacity(0.8F), 0.4F), "the lowest opacity of the shells decides if they are translucent");
        check(ColorElementPlans.bodyOf(fadePlan).alphaOfForm(0.8F) == 0.8F, "the body does not take an alpha that reaches only {1}");
        check(near(faded.shellOpacities().of(shell, "", 1F), 0.4F) && near(faded.shellOpacities().of(base, "", 1F), 0.8F), "the opacity of a shell is the one of the alphas that reach its render layers");

        ColorAlphaModifier everywhereFade = new ColorAlphaModifier();

        everywhereFade.alpha.set(0.5F);
        everywhereFade.renderLayers.included.set(RenderLayerSet.of(0, 1));

        ColorElementPlans everywherePlans = ColorElementPlans.of(alphaPlan(everywhereFade, env), null, twoShells, 0.8F, 0.4F, null);

        check(everywherePlans.isWhole() && near(everywherePlans.groups().get(0).opacity(), 0.4F), "an alpha that reaches both leaves the shells with the opacity of the body");

        /* A limb alpha: the shells compute theirs from the pose alpha the body had before the alphas that reach it were written */
        ColorAlphaModifier armFade = new ColorAlphaModifier();

        armFade.alpha.set(0.5F);
        armFade.targetFilter.scope.set(ModifierScope.LIMB.id);
        armFade.targetFilter.targets.set(Set.of("limb/arm"));
        armFade.renderLayers.included.set(shell);

        ColorPassPlan armPlan = alphaPlan(armFade, env);
        ColorElementPlans armElements = ColorElementPlans.of(armPlan, null, twoShells, 1F, 1F, Map.of("limb/arm", 0.8F));

        check(near(armElements.shellOpacities().of(shell, "limb/arm", 0.8F), 0.4F) && near(armElements.shellOpacities().of(shell, "limb/leg", 1F), 1F), "a limb alpha that reaches {1} fades the shells of that limb from the original pose alpha");
        check(near(armElements.shellOpacities().of(base, "limb/arm", 0.8F), 0.8F), "a limb alpha that does not reach {0} leaves the shells of {0} with the pose alpha");

        /* A mask that reaches only the shell: on the body the tint is drawn in full, on the shell it is restricted */
        ColorTintModifier maskedTint = tint("mt", 1F);
        ColorMaskModifier shellMask = new ColorMaskModifier();

        maskedTint.renderLayers.included.set(RenderLayerSet.of(0, 1));
        shellMask.instanceId.set("shellmask");
        shellMask.colorTargets.set(Set.of("mt"));
        shellMask.renderLayers.included.set(shell);

        ColorTable maskedTable = new ColorTable();

        maskedTint.contributeColor(new ColorTarget(null, maskedTable, ""), env);
        shellMask.contributeColor(new ColorTarget(null, maskedTable, ""), env);

        ColorElementPlans maskedElements = ColorElementPlans.of(maskedTable.plan(), null, twoShells, 1F, 1F, null);

        check(!maskedElements.isWhole() && maskedElements.body().steps().get(0).masks().isEmpty() && maskedElements.groups().get(0).plan().steps().get(0).masks().size() == 1, "the mask restricts the tint on the shells and leaves it in full on the body");

        /* Per membership glow on the shells */
        OutlineGeometryTable glowing = twoShells.withExtraGlow(1F, 2F, 0xFFFFFF, shell);
        List<OutlineGeometryLayer> glowLayers = glowing.formLayers();

        check(glowLayers.get(0).style().glow() > twoShells.formLayers().get(0).style().glow() && glowLayers.get(1).style().glow() == twoShells.formLayers().get(1).style().glow(), "an extra glow for one membership leaves the shells of the others as they are");

        /* RL6: one group of shells at a time, and the opacity of the form from the one of the body */
        OutlineGeometryTable groupOnlyBase = twoShells.onlyMembership(base);
        List<OutlineGeometryLayer> kept = groupOnlyBase.formLayers();

        check(kept.size() == 1 && kept.get(0).membership().equals(base) && near(kept.get(0).inflate(), twoShells.formLayers().get(1).inflate()), "a table with one group keeps the shells of that group where they are in the whole table (the hidden ones still count in the distance)");
        check(!groupOnlyBase.isEmpty() && twoShells.onlyMembership(RenderLayerSet.of(7)).isEmpty() && groupOnlyBase.memberships().equals(List.of(base)), "a table with a group that has no shell is empty, and the groups of a filtered table are the ones it draws");
        check(near(ShellGroupPasses.formOpacityOf(alphaPlan(everywhereFade, env), 0.4F), 0.8F), "the opacity before the alphas is recovered from the one of the body when the alphas multiply");
        check(near(ShellGroupPasses.formOpacityOf(ColorPassPlan.EMPTY, 0.6F), 0.6F), "with no alpha the opacity of the body is the one of the form");

        /* RL7: the parts of the Visual outline carry the render layers of their modifier; equal styles with other reach are not merged */
        OutlineTable halo = new OutlineTable();
        OutlineStyle haloStyle = new OutlineStyle(0xFFFFFFFF, 2F, false, 1F, 1F, 0F, true, OutlineScreenGradient.NONE, OutlineCubeLines.NONE);

        halo.contribute(haloStyle, List.of("limb/arm"), false);
        halo.contribute(haloStyle, List.of("limb/leg"), false, new RenderLayerReach(RenderLayerSet.of(0, 1)), shell);

        List<List<OutlinePart>> haloLayers = halo.layers(1F);
        int haloParts = 0;

        for (List<OutlinePart> layerParts : haloLayers)
        {
            haloParts += layerParts.size();
        }

        check(haloParts == 2, "two outlines with the same style and another reach are two parts");
        check(haloLayers.stream().flatMap(List::stream).anyMatch((part) -> part.output().equals(shell)) && haloLayers.stream().flatMap(List::stream).anyMatch((part) -> part.output().equals(base)), "each part keeps the layers of its contour (the output layer)");
        check(haloLayers.stream().flatMap(List::stream).anyMatch((part) -> part.reach().reaches(shell)) && haloLayers.stream().flatMap(List::stream).anyMatch((part) -> !part.reach().reaches(shell) && part.reach().reaches(base)), "each part keeps the reach of its modifier");

        if (failures > 0)
        {
            System.out.println("RenderLayersCheck FAILED (" + failures + ")");
            System.exit(1);
        }

        System.out.println("RenderLayersCheck OK");
    }

    private static ColorPassPlan onePlan(ColorTintModifier modifier, ModifierEnv env)
    {
        ColorTable table = new ColorTable();

        modifier.contributeColor(new ColorTarget(null, table, ""), env);

        return table.plan();
    }

    private static ColorPassPlan alphaPlan(ColorAlphaModifier modifier, ModifierEnv env)
    {
        ColorTable table = new ColorTable();

        modifier.contributeColor(new ColorTarget(null, table, ""), env);

        return table.plan();
    }

    private static boolean near(float a, float b)
    {
        return Math.abs(a - b) < 0.0001F;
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
