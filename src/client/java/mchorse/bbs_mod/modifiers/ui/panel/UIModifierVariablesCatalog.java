package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/**
 * Read-only catalog of the variables a modifier type exposes (context and
 * instance), shown by the "?" icon of the modifier inspector: formula name,
 * kind, value type, default and description, all localized.
 */
public class UIModifierVariablesCatalog extends UIElement
{
    private static final int GAP = 6;

    public UIModifierVariablesCatalog(IModifierType type)
    {
        super();

        this.column(2).vertical().stretch();

        this.add(new UIText().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_TITLE).color(Colors.WHITE, true).marginBottom(GAP));

        List<ExposedVariable> variables = ExposedVariableRegistry.INSTANCE.variablesOf(type);

        if (variables.isEmpty())
        {
            this.add(new UIText().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_EMPTY).color(Colors.setA(Colors.WHITE, 0.6F), true));

            return;
        }

        for (ExposedVariable variable : variables)
        {
            this.addEntry(variable);
        }

        if (type.supportsLimbTransforms())
        {
            this.addLimbEntry();
        }
    }

    /** One row for the per-limb variables, whose names depend on the bones of the form. */
    private void addLimbEntry()
    {
        int gray = Colors.setA(Colors.WHITE, 0.6F);

        this.add(new UIText().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_LIMB_NAME).color(Colors.WHITE, true));
        this.add(new UIText().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_LIMB_TITLE).color(gray, true));
        this.add(new UIText().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_KIND_INSTANCE).color(Colors.ACTIVE, true));
        this.add(new UIText().text(typeLabel(ExposedVariable.ValueType.FLOAT)).color(gray, true));
        this.add(new UIText().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_LIMB_DESCRIPTION).color(gray, true).marginBottom(GAP));
    }

    private void addEntry(ExposedVariable variable)
    {
        int gray = Colors.setA(Colors.WHITE, 0.6F);
        boolean writable = variable.isWritable();

        this.add(new UIText().text(IKey.constant(variable.formulaName())).color(Colors.WHITE, true));
        this.add(new UIText().text(L10n.lang(variable.nameKey())).color(gray, true));
        this.add(new UIText().text(writable
            ? UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_KIND_INSTANCE
            : UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_KIND_CONTEXT).color(writable ? Colors.ACTIVE : gray, true));
        this.add(new UIText().text(typeLabel(variable.type())).color(gray, true));

        if (writable)
        {
            this.add(new UIText().text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_DEFAULT.format(
                IKey.constant(defaultLabel(variable))
            )).color(gray, true));
        }

        this.add(new UIText().text(L10n.lang(variable.descriptionKey())).color(gray, true).marginBottom(GAP));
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
