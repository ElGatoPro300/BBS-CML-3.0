package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.overrides.ModifierOwnTime;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.types.variables.ModifierBindingVariables;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifierType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Read-only catalog of the variables a modifier type exposes (context and
 * instance), shown by the "?" icon of the modifier inspector: formula name,
 * kind, value type, default and description, all localized.
 */
public class UIModifierVariablesCatalog extends UIElement
{
    private static final int GAP = 6;
    /* Pixels between the wrapped lines of a paragraph, and between the rows of an entry (always the larger one) */
    private static final int LINE_GAP = 2;
    private static final int ROW_GAP = 4;
    private static final Pattern AXIS = Pattern.compile("(.+)_[xyz]");

    /* Written ids as a rule or a formula names them, for a binding with the id b1 and a bone arm */
    private static final List<String> EXTRA_EXAMPLES = List.of("var.binding.b1.phase", "var.binding.b1.bone.arm.phase");
    private static final List<String> WEIGHT_EXAMPLES = List.of(
        "var.binding.b1.weight.channel.x", "var.binding.b1.weight.bone.arm", "var.binding.b1.weight.mask.rotate_x"
    );

    public UIModifierVariablesCatalog(IModifierType type)
    {
        super();

        this.column(2).vertical().stretch();

        this.add(paragraph().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_TITLE).color(Colors.WHITE, true).marginBottom(GAP));

        List<ExposedVariable> variables = ExposedVariableRegistry.INSTANCE.variablesOf(type);

        if (variables.isEmpty())
        {
            this.add(paragraph().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_EMPTY).color(Colors.setA(Colors.WHITE, 0.6F), true));

            return;
        }

        String typeId = type.getId().toString();
        UISection context = UIModifierSections.section(
            "catalog." + typeId + ".context", UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_SECTION_CONTEXT, false
        );
        UISection single = UIModifierSections.section(
            "catalog." + typeId + ".values", UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_SECTION_VALUES, true
        );
        Map<String, List<ExposedVariable>> groups = new LinkedHashMap<>();

        for (ExposedVariable variable : variables)
        {
            Matcher axis = AXIS.matcher(variable.id());

            if (variable.isWritable() && axis.matches())
            {
                groups.computeIfAbsent(axis.group(1), (key) -> new ArrayList<>()).add(variable);
            }
        }

        List<UISection> sections = new ArrayList<>();

        for (ExposedVariable variable : variables)
        {
            Matcher axis = AXIS.matcher(variable.id());
            boolean grouped = variable.isWritable() && axis.matches() && groups.get(axis.group(1)).size() > 1;

            if (!grouped)
            {
                (variable.isWritable() ? single : context).fields.add(this.entry(variable));
            }
        }

        for (Map.Entry<String, List<ExposedVariable>> group : groups.entrySet())
        {
            if (group.getValue().size() < 2)
            {
                continue;
            }

            /* "Translate X" -> "Translate": the title of the group is the name without its axis. */
            String title = L10n.lang(group.getValue().get(0).nameKey()).get().replaceAll(" +[XYZxyz]$", "");
            UISection section = UIModifierSections.section("catalog." + typeId + "." + group.getKey(), IKey.constant(title), false);

            for (ExposedVariable variable : group.getValue())
            {
                section.fields.add(this.entry(variable));
            }

            sections.add(section);
        }

        this.addIfFilled(context);
        this.addIfFilled(single);

        for (UISection section : sections)
        {
            this.add(section);
        }

        if (type instanceof VariablesModifierType)
        {
            this.add(paragraph().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_DECLARED_NOTE).color(Colors.setA(Colors.WHITE, 0.6F), true));
        }

        if (ModifierBindingVariables.applies(type))
        {
            this.add(UIModifierSections.section(
                "catalog." + typeId + ".bindings", UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_BINDING_TITLE, true, this.bindingEntries(type)
            ));
        }

        for (ExposedVariableFamily family : type.getVariableFamilies())
        {
            this.add(UIModifierSections.section(
                "catalog." + typeId + "." + family.id(), L10n.lang(family.titleKey()), true, this.familyEntry(family)
            ));
        }
    }

    /**
     * A text whose wrapped lines are closer together than the rows of the entries, so a line break inside a paragraph is a
     * smaller step than the gap between two paragraphs.
     */
    private static UIText paragraph()
    {
        return new UIText().lineHeight(Batcher2D.getDefaultTextRenderer().getHeight() + LINE_GAP);
    }

    private void addIfFilled(UISection section)
    {
        if (!section.fields.getChildren().isEmpty())
        {
            this.add(section);
        }
    }

    /** The rows of one variable, grouped so a section can hold them. */
    private UIElement entry(ExposedVariable variable)
    {
        UIElement box = new UIElement();

        box.column(ROW_GAP).vertical().stretch();

        int gray = Colors.setA(Colors.WHITE, 0.6F);
        boolean writable = variable.isWritable();

        /* The time of a modifier is a target of the rules, not a value a formula reads: it has no var. name and its default is the tick the modifier would read */
        boolean time = ModifierOwnTime.ID.equals(variable.id());

        box.add(paragraph().text(IKey.constant(time ? variable.id() : variable.formulaName())).color(Colors.WHITE, true));
        box.add(paragraph().text(L10n.lang(variable.nameKey())).color(gray, true));
        box.add(paragraph().text(writable
            ? UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_KIND_INSTANCE
            : UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_KIND_CONTEXT).color(writable ? Colors.ACTIVE : gray, true));
        box.add(paragraph().text(typeLabel(variable.type())).color(gray, true));

        if (writable)
        {
            box.add(paragraph().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_DEFAULT.format(
                time ? UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_DEFAULT_TICK : IKey.constant(defaultLabel(variable))
            )).color(gray, true));
        }

        box.add(paragraph().text(L10n.lang(variable.descriptionKey())).color(gray, true));

        return box;
    }

    /** The rows for the variables of the Replay bindings, whose names depend on each binding. */
    private UIElement bindingEntries(IModifierType type)
    {
        UIElement box = new UIElement();
        int gray = Colors.setA(Colors.WHITE, 0.6F);

        box.column(GAP).vertical().stretch();

        if (!type.getPerTargetParams().isEmpty())
        {
            box.add(this.bindingEntry(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_BINDING_EXTRA_NAME, UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_BINDING_EXTRA_DESCRIPTION, gray, EXTRA_EXAMPLES));
        }

        box.add(this.bindingEntry(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_BINDING_WEIGHT_NAME, UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_BINDING_WEIGHT_DESCRIPTION, gray, WEIGHT_EXAMPLES));

        return box;
    }

    private UIElement bindingEntry(IKey name, IKey description, int gray, List<String> examples)
    {
        UIElement box = new UIElement();

        box.column(ROW_GAP).vertical().stretch();
        box.add(paragraph().text(name).color(Colors.WHITE, true));
        box.add(paragraph().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_KIND_INSTANCE).color(Colors.ACTIVE, true));
        box.add(paragraph().text(typeLabel(ExposedVariable.ValueType.FLOAT)).color(gray, true));
        box.add(paragraph().text(description).color(gray, true));
        box.add(paragraph().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_EXAMPLES).color(Colors.WHITE, true));

        for (String example : examples)
        {
            box.add(paragraph().text(IKey.constant(example)).color(gray, true));
        }

        return box;
    }

    /** One row for a family of per-limb variables, whose names depend on the bones of the form. */
    private UIElement familyEntry(ExposedVariableFamily family)
    {
        UIElement box = new UIElement();
        int gray = Colors.setA(Colors.WHITE, 0.6F);

        box.column(ROW_GAP).vertical().stretch();
        box.add(paragraph().text(L10n.lang(family.nameKey())).color(Colors.WHITE, true));
        box.add(paragraph().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_KIND_INSTANCE).color(Colors.ACTIVE, true));
        box.add(paragraph().text(typeLabel(family.params().get(0).type())).color(gray, true));
        box.add(paragraph().text(L10n.lang(family.descriptionKey())).color(gray, true));

        return box;
    }

    private static IKey typeLabel(ExposedVariable.ValueType type)
    {
        switch (type)
        {
            case INT:
                return UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_TYPE_INT;
            case BOOL:
                return UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_TYPE_BOOL;
            case COLOR:
                return UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_TYPE_COLOR;
            case ENUM:
                return UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_TYPE_ENUM;
            default:
                return UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_TYPE_FLOAT;
        }
    }

    /** Default as data: enum option id, color as hex, bool as 0 / 1, numbers as they are. */
    private static String defaultLabel(ExposedVariable variable)
    {
        double value = variable.defaultValue();

        switch (variable.type())
        {
            case ENUM:
            {
                int index = (int) value;

                return index >= 0 && index < variable.enumOptions().size()
                    ? variable.enumOptions().get(index)
                    : String.valueOf(index);
            }
            case COLOR:
                return String.format("#%08X", (int) (long) value);
            case INT:
            case BOOL:
                return String.valueOf((int) value);
            default:
                return String.valueOf(value);
        }
    }
}
