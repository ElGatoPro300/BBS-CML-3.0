package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.pose.ActionSlots;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Inspector of {@link VariablesModifier}: its name, and one block per declared
 * variable (name, type, publish check, default / keyed value, remove). A name
 * turns red while it is invalid or clashes (see {@link VariableNames}).
 */
public class UIVariablesModifierPanel extends UIModifierPanel
{
    private final UITextbox modifierName;
    private final UIButton addVariable;
    private final UIElement rows;
    private final UIElement ruleRows;
    private final UIButton addRule;
    private final UIVariablesLiveView live;
    private VariablesModifier variablesModifier;

    public UIVariablesModifierPanel()
    {
        this.modifierName = new UITextbox(64, (text) ->
        {
            if (this.variablesModifier != null)
            {
                this.variablesModifier.name.set(text);
                this.colorModifierName();
            }
        });
        this.addVariable = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_ADD, (b) -> this.add());
        this.rows = new UIElement();
        this.rows.column(6).vertical().stretch();
        this.ruleRows = new UIElement();
        this.ruleRows.column(8).vertical().stretch();
        this.addRule = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_ADD, (b) -> this.addRule());
        this.addVariable.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("variables.add"));
        this.addRule.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("variables.add_rule"));
        this.live = new UIVariablesLiveView(new UIVariablesLiveView.Source()
        {
            @Override
            public VariablesModifier modifier()
            {
                return UIVariablesModifierPanel.this.variablesModifier;
            }

            @Override
            public List<Modifier> host()
            {
                return UIVariablesModifierPanel.this.ruleModifiers();
            }

            @Override
            public ModifierKeyframeMaps maps()
            {
                return UIVariablesModifierPanel.this.animatableSink == null ? null : UIVariablesModifierPanel.this.animatableSink.getMaps();
            }

            @Override
            public ModifierKeyframeContext keyContext()
            {
                return UIVariablesModifierPanel.this.animatableSink == null
                    ? ModifierKeyframeContext.FORM_DEFAULTS
                    : UIVariablesModifierPanel.this.animatableSink.getKeyContext();
            }

            @Override
            public float tick()
            {
                return UIVariablesModifierPanel.this.animatableSink == null ? 0F : UIVariablesModifierPanel.this.animatableSink.getTick();
            }
        });

        this.mountLayout();
    }

    @Override
    protected boolean usesTargetChrome()
    {
        return false;
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_MODIFIER_NAME, this.modifierName));
        this.addTypeControl(UIModifierSections.section(
            "variables.declared", UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_SECTION_DECLARED, true, this.rows, this.addVariable
        ));
        this.addTypeControl(UIModifierSections.section(
            "variables.rules", UIKeys.FORMS_EDITORS_MODIFIERS_RULES_TITLE, true, this.ruleRows, this.addRule
        ));
        this.addTypeControl(UIModifierSections.section(
            "variables.live", UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_SECTION_LIVE, false, this.live
        ));
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.variablesModifier = modifier instanceof VariablesModifier ? (VariablesModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.variablesModifier == null)
        {
            return;
        }

        this.modifierName.setText(this.variablesModifier.name.get());
        this.colorModifierName();
        this.rebuildRows();
        this.rebuildRules();
        this.live.rebuild();
    }

    private void add()
    {
        if (this.variablesModifier == null)
        {
            return;
        }

        if (this.markUndoUnmergeable != null)
        {
            this.markUndoUnmergeable.run();
        }

        DeclaredVariable variable = new DeclaredVariable();

        variable.name.set(this.freshName());
        this.variablesModifier.variables.addVariable(variable);
        this.rebuildRows();
    }

    private void addRule()
    {
        if (this.variablesModifier == null)
        {
            return;
        }

        this.markStructural();
        this.variablesModifier.rules.addRule(new VariableRule());
        this.rebuildRules();
    }

    /** Bones of the form being edited, for the per-limb rule targets. */
    private List<String> formBones()
    {
        return this.form == null ? List.of() : FormUtilsClient.getBones(this.form);
    }

    /** Action slots of the form being edited, for the per-slot rule targets of the Action Overlay. */
    private List<String> formSlots()
    {
        return this.form == null ? List.of() : ActionSlots.of(this.form);
    }

    private void rebuildRules()
    {
        this.ruleRows.removeAll();

        if (this.variablesModifier != null)
        {
            List<VariableRule> rules = this.variablesModifier.rules.getAllTyped();

            for (int i = 0; i < rules.size(); i++)
            {
                VariableRule rule = rules.get(i);
                int index = i;

                this.ruleRows.add(new UIVariableRuleBlock(
                    rule,
                    this.variablesModifier,
                    this::ruleModifiers,
                    this::formBones,
                    this::formSlots,
                    this::markStructural,
                    this::relayoutInspector,
                    (direction) ->
                    {
                        this.markStructural();
                        this.variablesModifier.rules.moveRule(index, index + direction);
                        this.rebuildRules();
                    },
                    () ->
                    {
                        this.markStructural();
                        this.variablesModifier.rules.removeRule(rule);
                        this.rebuildRules();
                    },
                    this::unknownVariables
                ));
            }
        }

        this.relayoutInspector();
    }

    /** The timeline variables a formula names that the host cannot read, for the red mark. */
    private List<String> unknownVariables(String text)
    {
        return this.animatableSink == null ? List.of() : this.animatableSink.unknownVariables(text);
    }

    private void remove(DeclaredVariable variable)
    {
        if (this.variablesModifier == null)
        {
            return;
        }

        if (this.markUndoUnmergeable != null)
        {
            this.markUndoUnmergeable.run();
        }

        ModifierKeyframeMaps maps = this.animatableSink == null ? null : this.animatableSink.getMaps();

        if (maps != null)
        {
            String instanceId = this.variablesModifier.instanceId.get();

            maps.removeChannels(List.of(ModifierKeyframePaths.variablePath(
                instanceId, variable.uid.get()
            )));
        }

        this.variablesModifier.variables.removeVariable(variable);
        this.rebuildRows();
    }

    /** {@code variable}, {@code variable_2}, … — the first name nobody uses yet. */
    private String freshName()
    {
        Set<String> used = new HashSet<>();

        for (DeclaredVariable variable : this.variablesModifier.variables.getAllTyped())
        {
            used.add(variable.name.get());
        }

        String base = "variable";
        String name = base;

        for (int i = 2; used.contains(name); i++)
        {
            name = base + "_" + i;
        }

        return name;
    }

    private void rebuildRows()
    {
        this.rows.removeAll();

        if (this.variablesModifier != null)
        {
            for (DeclaredVariable variable : this.variablesModifier.variables.getAllTyped())
            {
                this.rows.add(this.createRow(variable));
            }
        }

        this.relayoutInspector();
    }

    private UIElement createRow(DeclaredVariable variable)
    {
        UITextbox name = new UITextbox(48, null);
        UITrackpad value = new UITrackpad((v) -> this.writeValue(variable, v.floatValue()));
        UIButton type = new UIButton(typeLabel(variable.type.get()), null);
        UIToggle published = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_PUBLISH, variable.published.get(), (b) ->
        {
            this.markStructural();
            variable.published.set(b.getValue());
            this.colorName(variable, name);
        });
        UIIcon remove = new UIIcon(Icons.REMOVE, (b) -> this.remove(variable));

        remove.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_REMOVE);
        type.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("variables.type"));
        value.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("variables.value"));
        published.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_PUBLISH_TOOLTIP);
        name.callback = (text) ->
        {
            variable.name.set(text);
            this.colorName(variable, name);
        };
        type.callback = (b) ->
        {
            this.markStructural();
            variable.type.set(DeclaredVariable.nextType(variable.type.get()));
            type.label = typeLabel(variable.type.get());
            this.configureValue(variable, value);
        };
        name.setText(variable.name.get());
        this.colorName(variable, name);
        this.wireAnimatableTrackpad(value, () -> this.valueParam(variable));
        this.configureValue(variable, value);
        value.setValue(this.readValue(variable));

        UIElement nameRow = UI.row(4, name, remove);

        remove.w(20);
        name.w(1F, -24);

        return UI.column(2, nameRow, UI.row(4, type, published), UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_VALUE, value));
    }

    private static IKey typeLabel(String type)
    {
        if (DeclaredVariable.TYPE_INT.equals(type))
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_TYPE_INT;
        }

        return DeclaredVariable.TYPE_BOOL.equals(type)
            ? UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_TYPE_BOOL
            : UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_TYPE_FLOAT;
    }

    private void configureValue(DeclaredVariable variable, UITrackpad value)
    {
        switch (variable.getValueType())
        {
            case BOOL:
                value.limit(0D, 1D, true);
                break;
            case INT:
                value.integer();
                value.limit(-1000000D, 1000000D, true);
                break;
            default:
                value.limit(-1000000D, 1000000D, false);
                break;
        }
    }

    private void markStructural()
    {
        if (this.markUndoUnmergeable != null)
        {
            this.markUndoUnmergeable.run();
        }
    }

    private String valueParam(DeclaredVariable variable)
    {
        return ModifierKeyframePaths.variableParam(variable.uid.get());
    }

    private void writeValue(DeclaredVariable variable, float value)
    {
        if (this.animatableSink != null)
        {
            this.animatableSink.writeFloat(this.valueParam(variable), value);
        }
        else
        {
            variable.value.set(value);
        }
    }

    private float readValue(DeclaredVariable variable)
    {
        return this.animatableSink != null
            ? this.animatableSink.readFloat(this.valueParam(variable), variable.value.get())
            : variable.value.get();
    }

    private void colorModifierName()
    {
        boolean valid = VariableNames.isIdentifier(this.variablesModifier.name.get()) && !this.modifierNameTaken();

        this.modifierName.setColor(valid ? Colors.WHITE : Colors.RED, true);
    }

    /** The other modifiers that something can see at once with this one: in two body parts apart the same name is no problem. */
    private List<Modifier> seenTogether()
    {
        VariablesModifier own = this.variablesModifier;

        return this.ruleModifiers().stream().filter((other) -> other != own && (RuleReach.reaches(own, other) || RuleReach.reaches(other, own))).toList();
    }

    private boolean modifierNameTaken()
    {
        String name = this.variablesModifier.name.get();

        for (Modifier other : this.seenTogether())
        {
            if (other instanceof VariablesModifier variables && name.equals(variables.name.get()))
            {
                return true;
            }
        }

        return false;
    }

    private void colorName(DeclaredVariable variable, UITextbox box)
    {
        VariableNames.Result result = this.checkName(variable);

        box.setColor(result == VariableNames.Result.OK ? Colors.WHITE : Colors.RED, true);
        box.tooltip(reason(result));
    }

    private VariableNames.Result checkName(DeclaredVariable variable)
    {
        List<String> others = new ArrayList<>();

        for (DeclaredVariable other : this.variablesModifier.variables.getAllTyped())
        {
            if (other != variable)
            {
                others.add(other.name.get());
            }
        }

        return VariableNames.check(variable.name.get(), others, this.publishedNames(), variable.published.get());
    }

    /** Names published by the other Variables modifiers of the host, bare and qualified. */
    private Set<String> publishedNames()
    {
        Set<String> names = new HashSet<>();

        for (Modifier other : this.seenTogether())
        {
            if (!(other instanceof VariablesModifier variables))
            {
                continue;
            }

            for (DeclaredVariable variable : variables.variables.getAllTyped())
            {
                if (variable.published.get())
                {
                    names.add(variable.name.get());
                }
            }
        }

        return names;
    }

    private static IKey reason(VariableNames.Result result)
    {
        switch (result)
        {
            case EMPTY:
                return UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_NAME_EMPTY;
            case INVALID:
                return UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_NAME_INVALID;
            case RESERVED:
                return UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_NAME_RESERVED;
            case DUPLICATE_LOCAL:
                return UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_NAME_DUPLICATE;
            case DUPLICATE_PUBLISHED:
                return UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_NAME_DUPLICATE_PUBLISHED;
            default:
                return IKey.EMPTY;
        }
    }
}
