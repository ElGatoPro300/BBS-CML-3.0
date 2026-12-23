import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.modifiers.ModifierProfiler.Section;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorTable;
import mchorse.bbs_mod.modifiers.color.ColorTintModifier;
import mchorse.bbs_mod.modifiers.effects.ColorTarget;
import mchorse.bbs_mod.modifiers.effects.GlintTarget;
import mchorse.bbs_mod.modifiers.effects.IColorModifier;
import mchorse.bbs_mod.modifiers.effects.IGlintModifier;
import mchorse.bbs_mod.modifiers.effects.IMaterialModifier;
import mchorse.bbs_mod.modifiers.effects.IOutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.effects.IOutlineModifier;
import mchorse.bbs_mod.modifiers.effects.MaterialTarget;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.OutlineGeometryTarget;
import mchorse.bbs_mod.modifiers.effects.OutlineTarget;
import mchorse.bbs_mod.modifiers.glint.GlintClock;
import mchorse.bbs_mod.modifiers.glint.GlintModifier;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.material.MaterialModifier;
import mchorse.bbs_mod.modifiers.material.MaterialTable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.outline.OutlineModifier;
import mchorse.bbs_mod.modifiers.outline.OutlineTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryModifier;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapabilities;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapability;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapabilityCollect;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapabilityTables;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameCache;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameClock;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.modifiers.runtime.ModifierStackWalk;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.pose.Transform;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Checks phase R2 of the modifiers audit, run with {@code -Dbbs.debug.modifierProfile=true}: the single capability walk gives
 * the same tables as one walk per capability did; the tables are reused while the frame of the client and the arming stay the
 * same and collected again otherwise; nothing is reused before the client advances the clock; and the result of the rules is
 * worked out once per arming and frame, then put back on the maps by the other walks.
 */
public class ModifierCapabilityCheck
{
    private static final long SECOND = 1_000_000_000L;
    private static final float TICK = 12F;

    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static class Setup
    {
        private final Form form = new LabelForm();
        private final ModifierStack context = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
        private final ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        private final ColorTintModifier tint = new ColorTintModifier();
        private final GlintModifier glint = new GlintModifier();
        private final OutlineModifier outline = new OutlineModifier();
        private final OutlineGeometryModifier outlineGeometry = new OutlineGeometryModifier();
        private final MaterialModifier material = new MaterialModifier();
        private final VariablesModifier variables = new VariablesModifier();

        private Setup()
        {
            this.tint.colorR.set(0.4F);
            this.tint.colorG.set(0.8F);

            /* A rule that changes a parameter, so the rules leave a result on the maps */
            VariableRule rule = new VariableRule("intensity");

            rule.targetModifier.set(this.glint.instanceId.get());
            rule.targetParam.set("intensity");
            rule.mode.set(RuleMode.EXPRESSION.id);
            rule.expression.set("0.25");
            this.variables.rules.addRule(rule);

            this.context.addModifier(this.variables);
            this.context.addModifier(this.tint);
            this.context.addModifier(this.glint);
            this.context.addModifier(this.outline);
            this.context.addModifier(this.outlineGeometry);
            this.context.addModifier(this.material);
        }

        private void arm()
        {
            this.form.modifierPlayback.set(ModifierKeyframeContext.FILM_REPLAY, this.maps, TICK, this.context);
        }
    }

    /** What a type outside of the core brings: its interface and its table. */
    private interface IWeightModifier
    {
        void contributeWeight(List<String> table, String prefix, ModifierEnv env);
    }

    /** A modifier with that table and one of the old ones. */
    private static class WeightModifier extends ColorTintModifier implements IWeightModifier
    {
        private final String name;

        private WeightModifier(String name)
        {
            this.name = name;
        }

        @Override
        public void contributeWeight(List<String> table, String prefix, ModifierEnv env)
        {
            table.add(this.name + "@" + env.tick());
        }
    }

    /** A new table is one registration: the collector, the walk and the tables of the others do not change. */
    private static void checkRegistered()
    {
        Form form = new LabelForm();
        WeightModifier first = new WeightModifier("first");
        WeightModifier off = new WeightModifier("off");
        WeightModifier last = new WeightModifier("last");

        off.muted.set(true);
        first.colorR.set(0.5F);

        for (Modifier modifier : List.of(first, off, last))
        {
            form.modifiers.addModifier(modifier);
        }

        ModifierCapabilityTables before = weights(form);
        ModifierCapability<String> weight = ModifierCapabilities.register(
            "weight", IWeightModifier.class, () -> new ArrayList<String>(),
            (modifier, table, place, env, pass) -> modifier.contributeWeight(table, place.prefix(), env),
            (table, pass) -> table.isEmpty() ? null : String.join(" ", table)
        );
        ModifierCapabilityTables after = weights(form);

        check("first@7.0 last@7.0".equals(after.get(weight)), "a registered capability collects its table in the order of the stack: " + after.get(weight));
        check(before.get(weight) == null, "tables collected before it was registered have nothing of it");
        check(before.color().equals(after.color()) && !after.color().isEmpty(), "the same modifier still gives its colour");
        check(weights(new LabelForm()) == ModifierCapabilityTables.NONE, "a form with no modifiers has no tables");

        boolean refused = false;

        try
        {
            ModifierCapabilities.register("weight", IWeightModifier.class, () -> new ArrayList<String>(), (modifier, table, place, env, pass) -> {}, (table, pass) -> table);
        }
        catch (IllegalArgumentException e)
        {
            refused = true;
        }

        check(refused, "two capabilities cannot have the same id");
    }

    private static ModifierCapabilityTables weights(Form form)
    {
        return ModifierCapabilityCollect.collect(form, ModifierKeyframeContext.FORM_DEFAULTS, null, 7F, null, ColorLimits.DEFAULT, Float.NaN);
    }

    /** The tables as separate walks give them. */
    private record Separate(ColorPassPlan color, GlintTable glint, MaterialTable material, OutlineTable outline, OutlineGeometryTable outlineGeometry)
    {}

    /** The tables as the five walks of one capability each gave them before the single walk. */
    private static Separate separate(Setup setup)
    {
        Form form = setup.form;
        ColorTable color = new ColorTable();
        GlintTable glint = new GlintTable();
        MaterialTable material = new MaterialTable();
        OutlineTable outline = new OutlineTable();
        OutlineGeometryTable outlineGeometry = new OutlineGeometryTable();

        boolean colorReached = ModifierStackWalk.walk(form, ModifierKeyframeContext.FILM_REPLAY, setup.maps, TICK, setup.context,
            (modifier) -> modifier instanceof IColorModifier,
            (modifier, place, env) -> ((IColorModifier) modifier).contributeColor(new ColorTarget(form, color, place.prefix()), env));
        boolean glintReached = ModifierStackWalk.walk(form, ModifierKeyframeContext.FILM_REPLAY, setup.maps, TICK, setup.context,
            (modifier) -> modifier instanceof IGlintModifier,
            (modifier, place, env) ->
            {
                int before = glint.size();

                ((IGlintModifier) modifier).contributeGlint(new GlintTarget(form, glint, place.prefix()), env);

                if (TICK > env.tick())
                {
                    glint.delayFrom(before, (TICK - env.tick()) * GlintClock.TICK_MS / 1000F);
                }
            });
        boolean materialReached = ModifierStackWalk.walk(form, ModifierKeyframeContext.FILM_REPLAY, setup.maps, TICK, setup.context,
            (modifier) -> modifier instanceof IMaterialModifier,
            (modifier, place, env) -> ((IMaterialModifier) modifier).contributeMaterial(new MaterialTarget(form, material, place.prefix()), env));
        boolean outlineReached = ModifierStackWalk.walk(form, ModifierKeyframeContext.FILM_REPLAY, setup.maps, TICK, setup.context,
            (modifier) -> modifier instanceof IOutlineModifier,
            (modifier, place, env) -> ((IOutlineModifier) modifier).contributeOutline(new OutlineTarget(form, outline, place.prefix()), env));
        boolean geometryReached = ModifierStackWalk.walk(form, ModifierKeyframeContext.FILM_REPLAY, setup.maps, TICK, setup.context,
            (modifier) -> modifier instanceof IOutlineGeometryModifier,
            (modifier, place, env) -> ((IOutlineGeometryModifier) modifier).contributeOutlineGeometry(new OutlineGeometryTarget(form, outlineGeometry, place.prefix()), env));

        return new Separate(
            colorReached ? color.plan(ColorLimits.DEFAULT) : ColorPassPlan.EMPTY,
            glintReached && !glint.isEmpty() ? glint : null,
            materialReached && !material.isEmpty() ? material : null,
            outlineReached && !outline.isEmpty() ? outline : null,
            geometryReached && !outlineGeometry.isEmpty() ? outlineGeometry : null
        );
    }

    private static void same(Separate expected, ModifierCapabilityTables actual)
    {
        check(expected.color().equals(actual.color()), "the colour plan of the single walk");
        check(!actual.color().isEmpty(), "the tint gives a colour plan");
        check((expected.glint() == null) == (actual.glint() == null), "the glint table is there in both");
        check(expected.glint() == null || expected.glint().layers().equals(actual.glint().layers()), "the glint layers of the single walk");
        check(actual.glint() != null && actual.glint().layers().get(0).style().intensity() == 0.25F, "the rule reaches the glint");
        check((expected.material() == null) == (actual.material() == null), "the material table is there in both");
        check((expected.outline() == null) == (actual.outline() == null), "the outline table is there in both");
        check(expected.outline() == null || (expected.outline().layerCount() == actual.outline().layerCount()
            && Objects.equals(expected.outline().formStyle(), actual.outline().formStyle())
            && expected.outline().limbs().equals(actual.outline().limbs())), "the outline of the single walk");
        check((expected.outlineGeometry() == null) == (actual.outlineGeometry() == null), "the geometry table is there in both");
        check(expected.outlineGeometry() == null || (expected.outlineGeometry().formLayers().equals(actual.outlineGeometry().formLayers())
            && expected.outlineGeometry().memberships().equals(actual.outlineGeometry().memberships())), "the geometry outline of the single walk");
    }

    private static String line(String report, Section section)
    {
        for (String line : report.split("\n"))
        {
            if (line.trim().startsWith(section.label))
            {
                return line;
            }
        }

        return "";
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "modifier-capability-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        Setup setup = new Setup();

        setup.arm();

        /* Same tables as the five walks gave, before the client renders frames (nothing is reused yet) */
        check(!ModifierFrameCache.enabled(), "nothing is reused before the clock advances");
        same(separate(setup), ModifierCapabilityCollect.collect(setup.form, ModifierKeyframeContext.FILM_REPLAY, setup.maps, TICK, setup.context, ColorLimits.DEFAULT, Float.NaN));
        check(ModifierCapabilityCollect.of(setup.form, ColorLimits.DEFAULT, 0F) != ModifierCapabilityCollect.of(setup.form, ColorLimits.DEFAULT, 0F), "without frames every read collects");

        ModifierFrameClock.advance();

        ModifierCapabilityTables first = ModifierCapabilityCollect.of(setup.form, ColorLimits.DEFAULT, 0F);

        check(ModifierFrameCache.enabled(), "reuse is on once the clock advances");
        check(first == ModifierCapabilityCollect.of(setup.form, ColorLimits.DEFAULT, 0F), "the same frame and arming reuse the tables");

        setup.arm();

        ModifierCapabilityTables rearmed = ModifierCapabilityCollect.of(setup.form, ColorLimits.DEFAULT, 0F);

        check(rearmed != first, "a new arming collects again");

        ModifierFrameClock.advance();

        check(rearmed != ModifierCapabilityCollect.of(setup.form, ColorLimits.DEFAULT, 0F), "a new frame collects again");
        same(separate(setup), ModifierCapabilityCollect.of(setup.form, ColorLimits.DEFAULT, 0F));

        /* The rules: worked out once per arming and frame, the other walks put the result back on the maps */
        long now = 1000L * SECOND;

        ModifierFrameClock.advance();
        setup.arm();

        /* Close a window first, so the next one counts only what follows (one frame) */
        ModifierProfiler.endFrame(now);
        ModifierProfiler.endFrame(now + 6L * SECOND);

        ModifierPosePlayback.applyToFormTransform(new Transform(), setup.form, ModifierKeyframeContext.FILM_REPLAY, setup.maps, TICK, setup.context);

        Object evaluated = setup.maps.getEvaluationOverrides();

        setup.maps.setEvaluationOverrides(null);
        ModifierCapabilityCollect.of(setup.form, ColorLimits.DEFAULT, 0F);

        check(evaluated != null, "the rule leaves a result");
        check(setup.maps.getEvaluationOverrides() == evaluated, "the capability walk puts the same result back on the maps");

        String report = ModifierProfiler.endFrame(now + 12L * SECOND);

        check(report != null && line(report, Section.RULES).contains(" 1.0 "), "one preparation of the rules");
        check(report != null && line(report, Section.RULES_REUSED).trim().endsWith("1.0"), "the other walk reuses it");

        checkRegistered();

        System.out.println(failures == 0 ? "ModifierCapabilityCheck OK" : failures + " failure(s)");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
