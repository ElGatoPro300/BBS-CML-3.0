import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.values.ValueActionsOverlay;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.modifiers.formula.MathModifier;
import mchorse.bbs_mod.modifiers.formula.ReplaceModifier;
import mchorse.bbs_mod.modifiers.formula.ValueFormula;
import mchorse.bbs_mod.modifiers.geometry.GeometryTable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.material.MaterialModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesModifier;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesTable;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsModifier;
import mchorse.bbs_mod.modifiers.pbr.PbrValues;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.modifiers.rope.LeashModifier;
import mchorse.bbs_mod.modifiers.rope.RopeModifier;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapabilityCollect;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapabilityTables;
import mchorse.bbs_mod.modifiers.runtime.ModifierPosePlayback;
import mchorse.bbs_mod.modifiers.smear.SmearModifier;
import mchorse.bbs_mod.modifiers.spring.SpringModifier;
import mchorse.bbs_mod.modifiers.bevel.BevelModifier;
import mchorse.bbs_mod.modifiers.bevel.BevelTable;
import mchorse.bbs_mod.modifiers.wind.WindModifier;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.pose.Transform;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Checks the shape every built-in modifier type has to have (see "Authoring contract" in how-to-modifier.md), so a new type
 * is held to it without anyone having to remember: the package row {@code enabled} is animatable but never a child row,
 * every keyable id is a keyable value of the instance, and the lists that point into each other agree.
 */
public class ModifierTypeContractCheck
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

    /** The rule of the render layers (section 8 of the blueprint): an element is reached when it shares a layer with the included ones. */
    private static void checkRenderLayerRule()
    {
        RenderLayerSet base = RenderLayerSet.BASE;
        RenderLayerSet shell = RenderLayerSet.of(1);

        check(RenderLayerReach.DEFAULT.reaches(base) && !RenderLayerReach.DEFAULT.reaches(shell), "render layers: the default reaches the base and not layer 1");
        check(new RenderLayerReach(RenderLayerSet.of(0, 1)).reaches(base) && new RenderLayerReach(RenderLayerSet.of(0, 1)).reaches(shell), "render layers: {0,1} reaches both");
        check(!new RenderLayerReach(RenderLayerSet.of(1)).reaches(base) && new RenderLayerReach(RenderLayerSet.of(1)).reaches(shell), "render layers: {1} reaches only the shell");
        check(new RenderLayerReach(RenderLayerSet.of(1)).reaches(RenderLayerSet.of(0, 1)), "render layers: an element in {0,1} is reached through 1");
        check(!new RenderLayerReach(RenderLayerSet.EMPTY).reaches(base), "render layers: the empty list reaches nothing");
        check(RenderLayerSet.of(-1, 256, 5).toList().equals(List.of(5)), "render layers: numbers out of range are ignored");
    }

    /** A modifier of an animation state follows its fade as if its envelope was lower, and one of the form does not notice the state. */
    private static void checkFade()
    {
        ShakeModifier shake = new ShakeModifier();
        MathModifier math = new MathModifier();
        ReplaceModifier replace = new ReplaceModifier();
        MaterialModifier material = new MaterialModifier();

        shake.amount.set(1F);
        math.formula.set("2");
        replace.formula.set("2");
        material.smoothness.set(0.8F);

        for (Modifier modifier : List.of(shake, math, replace, material, new LeashModifier(), new SmearModifier(), new MotionLinesModifier(), new SpringModifier(), new WindModifier(), new BevelModifier()))
        {
            String name = modifier.getType().path;
            String full = drawn(modifier, true, 1F);
            String half = drawn(modifier, true, 0.5F);

            check(!half.equals(full), name + ": it follows the fade of its state");
            check(drawn(modifier, false, 0.5F).equals(drawn(modifier, false, 1F)), name + ": the fade of a state leaves the modifiers of the form alone");
            check(drawn(modifier, true, Float.NaN).equals(drawn(modifier, true, 0F)), name + ": a fade that is not a number is none");

            modifier.envelope.set(0.5F);
            check(drawn(modifier, true, 1F).equals(half), name + ": half of the fade is half of the envelope");
        }
    }

    /** What a modifier does to a form that plays a state, as text. */
    private static String drawn(Modifier modifier, boolean ofState, float fade)
    {
        Form form = new LabelForm();
        ModifierStack context = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.STATE);
        ModifierKeyframeContext keys = ModifierKeyframeContext.ANIMATION_STATE;
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        Transform transform = new Transform();

        (ofState ? context : form.modifiers).addModifier(modifier);
        form.modifierPlayback.set(keys, maps, 7F, context);
        form.modifierPlayback.setBlend(fade);
        ModifierPosePlayback.applyToFormTransform(transform, form, keys, maps, 7F, context);

        ModifierCapabilityTables tables = ModifierCapabilityCollect.collect(form, keys, maps, 7F, context, ColorLimits.DEFAULT, Float.NaN);
        PbrValues values = tables.material() == null ? PbrValues.EMPTY : tables.material().resolve(null, null);
        String ropes = tables.rope() == null ? "" : tables.rope().entries().stream().map((rope) -> String.valueOf(rope.settings().opacity())).toList().toString();

        GeometryTable geometry = tables.get(GeometryTable.CAPABILITY);
        String shapes = geometry == null ? "" : geometry.entries().stream().map((entry) -> entry.effect().toString()).toList().toString();
        MotionLinesTable motionLines = tables.get(MotionLinesTable.CAPABILITY);
        String lines = motionLines == null ? "" : motionLines.entries().stream().map((entry) -> entry.all().toString()).toList().toString();
        BevelTable bevel = tables.get(BevelTable.CAPABILITY);
        String edges = bevel == null ? "" : String.valueOf(bevel.plan(List.of(), (bone) -> null));

        return transform.translate + " " + transform.scale + " " + transform.rotate + " " + values + " " + ropes + " " + shapes + " " + lines + " " + edges;
    }

    /** The role of a type and the storage of the render layers: default omitted from the data, round trip, not animatable. */
    private static void checkRenderLayers(IModifierType type, String name)
    {
        Modifier modifier = type.create();

        check(type.getRenderLayerRole() != null, name + ": the render layer role is declared");
        /* The ropes, the motion lines and the particles start in layer 1, so what is made for their holder does not reach them */
        boolean standard = modifier instanceof RopeModifier
            ? modifier.renderLayers.included.get().equals(RopeModifier.DEFAULT_LAYERS)
            : modifier instanceof MotionLinesModifier
            ? modifier.renderLayers.included.get().equals(MotionLinesModifier.DEFAULT_LAYERS)
            : modifier instanceof ParticleEffectsModifier
            ? modifier.renderLayers.included.get().equals(ParticleEffectsModifier.DEFAULT_LAYERS)
            : modifier.renderLayers.reach().isDefault();

        check(standard, name + ": a new instance starts with its default render layers");
        check(!modifier.toData().asMap().has("render_layers"), name + ": the default render layers (included and output) are not stored");
        check(!type.getAnimatableParams().contains("render_layers") && !type.getDopeTrackParams().contains("render_layers"), name + ": the render layers are not animatable");

        modifier.renderLayers.included.set(RenderLayerSet.of(1, 2));
        modifier.renderLayers.output.set(RenderLayerSet.of(2));

        Modifier copy = type.create();
        BaseType stored = modifier.toData().asMap().get("render_layers");

        check(stored != null, name + ": non-default render layers are stored with the modifier");

        copy.renderLayers.fromData(stored);

        check(copy.renderLayers.output.get().equals(RenderLayerSet.of(2)), name + ": the output layer survives a round trip");
        check(copy.renderLayers.reach().equals(modifier.renderLayers.reach()) && !copy.renderLayers.reach().isDefault(), name + ": the render layers survive a round trip");

        modifier.renderLayers.included.set(RenderLayerSet.EMPTY);
        modifier.renderLayers.output.set(RenderLayerSet.BASE);

        Modifier emptied = type.create();

        emptied.renderLayers.fromData(modifier.toData().asMap().get("render_layers"));

        check(emptied.renderLayers.included.get().isEmpty(), name + ": an empty included list is stored and read back empty (it is not the default {0})");
    }

    public static void main(String[] args) throws IOException
    {
        /* The forms read the settings of the mod */
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "modifier-type-contract-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        check(ModifierRegistry.INSTANCE.all().size() >= 4, "the built-in types are registered");

        checkRenderLayerRule();

        Set<String> ids = new HashSet<>();
        String english = Files.readString(Path.of("src/client/resources/assets/bbs/assets/strings/en_us.json"), StandardCharsets.UTF_8);

        checkFade();

        for (IModifierType type : ModifierRegistry.INSTANCE.all())
        {
            String name = String.valueOf(type.getId());
            Modifier modifier = type.create();
            List<String> animatable = type.getAnimatableParams();
            List<String> dope = type.getDopeTrackParams();

            check(ids.add(name), name + ": the id is unique");
            check(modifier != null && type.getId().equals(modifier.getType()), name + ": create() returns an instance of the same type");
            check(animatable.contains("enabled"), name + ": enabled is animatable (it is the package row)");
            check(!dope.contains("enabled"), name + ": enabled is not also a child row (getDopeTrackParams must leave it out)");
            checkRenderLayers(type, name);
            check(new HashSet<>(animatable).containsAll(dope), name + ": every child row is animatable");
            check(dope.containsAll(type.getPerTargetParams()), name + ": every per-target param is a child row");
            check(new HashSet<>(animatable).size() == animatable.size() && new HashSet<>(dope).size() == dope.size(), name + ": no id is listed twice");

            Set<String> grouped = new HashSet<>();
            Set<String> groupIds = new HashSet<>();

            for (DopeParamGroup group : type.getDopeParamGroups())
            {
                check(groupIds.add(group.id()) && !group.params().isEmpty(), name + ": the group '" + group.id() + "' has a unique id and at least one track");

                for (String param : group.params())
                {
                    check(dope.contains(param), name + ": the track '" + param + "' of the group '" + group.id() + "' is a child row");
                    check(grouped.add(param), name + ": the track '" + param + "' is in one group only");
                }
            }

            for (String id : animatable)
            {
                check(modifier.get(id) instanceof BaseKeyframeFactoryValue<?>, name + ": animatable '" + id + "' is a keyable value of the instance");
            }

            check(animatable.contains("envelope") == type.supportsEnvelope(), name + ": envelope is animatable exactly when the type supports it (supportsEnvelope)");
            check(!type.supportsEnvelope() || dope.contains("envelope"), name + ": a type that supports the envelope lists it as a child row");
            for (ExposedVariable variable : type.getExposedVariables())
            {
                if (variable.type() != ValueType.ENUM)
                {
                    continue;
                }

                for (String option : variable.enumOptions())
                {
                    String key = "\"" + variable.nameKey() + "." + option + "\"";

                    check(english.contains(key), name + ": the enum option '" + option + "' of '" + variable.id() + "' has a label " + key + " in en_us.json");
                }
            }

            /* Variables contract: everything a rule or a formula can reach is declared, so the catalog lists it */
            ExposedVariableRegistry variables = ExposedVariableRegistry.INSTANCE;

            for (String id : animatable)
            {
                /* A link (an image), a text (the replay a mask follows) or the actions of an Action Overlay is keyed but no rule or formula can write it, so it is not a variable */
                if (modifier.get(id) instanceof ValueLink
                    || modifier.get(id) instanceof ValueString
                    || modifier.get(id) instanceof ValueActionsOverlay
                    || modifier.get(id) instanceof ValueFormula)
                {
                    continue;
                }

                check(variables.find(type, id) != null, name + ": the parameter '" + id + "' is a declared variable");
            }

            for (String id : type.getPerTargetParams())
            {
                boolean inFamily = false;

                for (ExposedVariableFamily family : type.getVariableFamilies())
                {
                    inFamily |= family.paramIds().contains(id);
                }

                check(inFamily, name + ": the per-target parameter '" + id + "' has a per-limb variable in a family");
            }

            for (String component : type.getComponentMaskOptions(type.getSupportedScopes().get(0)))
            {
                check(variables.find(type, "mask." + component) != null, name + ": the mask component '" + component + "' is a declared variable");
            }

            if (type.supportsScope(ModifierScope.REPLAY))
            {
                for (String weight : List.of("weight.form", "weight.limb", "weight.replay"))
                {
                    check(variables.find(type, weight) != null, name + ": the scope weight '" + weight + "' is a declared variable");
                }
            }

            for (ExposedVariable variable : variables.variablesOf(type))
            {
                check(english.contains("\"" + variable.nameKey() + "\""), name + ": the name of '" + variable.id() + "' has a string " + variable.nameKey());
                check(english.contains("\"" + variable.descriptionKey() + "\""), name + ": the description of '" + variable.id() + "' has a string " + variable.descriptionKey());
            }

            for (ExposedVariableFamily family : type.getVariableFamilies())
            {
                for (String key : List.of(family.titleKey(), family.nameKey(), family.descriptionKey()))
                {
                    check(english.contains("\"" + key + "\""), name + ": the family '" + family.id() + "' has a string " + key);
                }
            }

            check(!type.getSupportedScopes().isEmpty(), name + ": it supports at least one scope");

            for (ModifierScope scope : type.getSupportedScopes())
            {
                check(type.supportsScope(scope), name + ": supportsScope agrees with getSupportedScopes for " + scope);
            }
        }

        if (failures > 0)
        {
            System.out.println("ModifierTypeContractCheck FAILED (" + failures + ")");
            System.exit(1);
        }

        System.out.println("ModifierTypeContractCheck OK");
    }
}
