import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;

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

    public static void main(String[] args) throws IOException
    {
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        check(ModifierRegistry.INSTANCE.all().size() >= 4, "the built-in types are registered");

        Set<String> ids = new HashSet<>();
        String english = Files.readString(Path.of("src/client/resources/assets/bbs/assets/strings/en_us.json"), StandardCharsets.UTF_8);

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
            check(new HashSet<>(animatable).containsAll(dope), name + ": every child row is animatable");
            check(dope.containsAll(type.getPerTargetParams()), name + ": every per-target param is a child row");
            check(new HashSet<>(animatable).size() == animatable.size() && new HashSet<>(dope).size() == dope.size(), name + ": no id is listed twice");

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
