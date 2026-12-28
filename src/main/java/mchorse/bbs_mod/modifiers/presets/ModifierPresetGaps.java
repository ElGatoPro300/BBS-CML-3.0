package mchorse.bbs_mod.modifiers.presets;

import mchorse.bbs_mod.film.variables.VariableReferences;
import mchorse.bbs_mod.forms.FormPropertyPaths;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What the modifiers of a preset point at that is not where they landed: limbs of the form, variables of the timeline and properties
 * of the form that Replay / Properties bindings read. The modifiers keep all of it as it was (D-2): this only says what is missing, so
 * the author can fix it, and the panels mark the same things in red. Zero-UI.
 *
 * @param limbs      target ids that do not resolve in the form
 * @param variables  names of variables that do not exist
 * @param properties property paths of the bindings that the form does not have
 */
public record ModifierPresetGaps(List<String> limbs, List<String> variables, List<String> properties)
{
    public boolean isEmpty()
    {
        return this.limbs.isEmpty() && this.variables.isEmpty() && this.properties.isEmpty();
    }

    /**
     * @param added          the modifiers that went in
     * @param maps           where their field expressions are, or {@code null}
     * @param resolvedLimbs  the target ids that resolve in the form, or {@code null} when it cannot be told (no limb is reported)
     * @param variableExists whether a variable of the timeline can be read, or {@code null} when it cannot be told
     * @param form           the form the bindings read, or {@code null}
     */
    public static ModifierPresetGaps of(List<Modifier> added, ModifierKeyframeMaps maps, Set<String> resolvedLimbs, Predicate<String> variableExists, Form form)
    {
        Set<String> limbs = new LinkedHashSet<>();
        Set<String> variables = new LinkedHashSet<>();
        Set<String> properties = new LinkedHashSet<>();

        for (Modifier modifier : added)
        {
            if (resolvedLimbs != null)
            {
                Set<String> targets = new LinkedHashSet<>(modifier.targetFilter.targets.get());

                modifier.otherLimbs().forEach((other) -> targets.addAll(other.get()));

                for (String target : targets)
                {
                    if (!resolvedLimbs.contains(target))
                    {
                        limbs.add(target);
                    }
                }
            }

            if (variableExists != null)
            {
                for (String text : texts(modifier, maps))
                {
                    variables.addAll(VariableReferences.unknown(text, variableExists));
                }
            }

            if (form != null)
            {
                for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
                {
                    String path = binding.targetPath.get();

                    if (!path.isEmpty() && FormPropertyPaths.getProperty(form, path) == null)
                    {
                        properties.add(path);
                    }
                }
            }
        }

        return new ModifierPresetGaps(new ArrayList<>(limbs), new ArrayList<>(variables), new ArrayList<>(properties));
    }

    /** The formulas a modifier carries: its field expressions and, for a Variables modifier, the rules. */
    private static List<String> texts(Modifier modifier, ModifierKeyframeMaps maps)
    {
        List<String> texts = new ArrayList<>();

        if (maps != null)
        {
            String prefix = ModifierKeyframePaths.instancePrefix(modifier.instanceId.get());

            for (String path : maps.expressionPaths())
            {
                if (path.startsWith(prefix))
                {
                    texts.add(maps.getExpression(path));
                }
            }
        }

        if (modifier instanceof VariablesModifier variables)
        {
            for (VariableRule rule : variables.rules.getAllTyped())
            {
                texts.add(rule.condition.get());
                texts.add(rule.expression.get());
            }
        }

        return texts;
    }
}
