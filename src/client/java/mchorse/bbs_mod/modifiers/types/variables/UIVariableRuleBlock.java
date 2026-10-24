package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.instances.BindingVariableId;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.instances.LimbVariableId;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.overrides.OverrideOp;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * Editor of one {@link VariableRule}: mode button (cycles the modes, each shows
 * its own fields), operation, target picker, stop flag, activation, order and
 * removal. Formula and pattern fields turn red while invalid.
 */
public class UIVariableRuleBlock extends UIElement
{
    private final VariableRule rule;
    private final VariablesModifier owner;
    private final Supplier<List<Modifier>> host;
    private final Supplier<List<String>> bones;
    private final Runnable markUndo;
    private final Runnable relayout;
    private final IntConsumer move;
    private final Runnable remove;
    private final UIElement fields = new UIElement();
    private UIButton opButton;
    private UIButton modeButton;
    /* An Expression rule whose value is a plain number is shown as the input of its type until the user asks for the formula */
    private boolean formulaShown;

    public UIVariableRuleBlock(
        VariableRule rule,
        VariablesModifier owner,
        Supplier<List<Modifier>> host,
        Supplier<List<String>> bones,
        Runnable markUndo,
        Runnable relayout,
        IntConsumer move,
        Runnable remove
    )
    {
        super();

        this.rule = rule;
        this.owner = owner;
        this.host = host;
        this.bones = bones;
        this.markUndo = markUndo;
        this.relayout = relayout;
        this.move = move;
        this.remove = remove;

        this.column(2).vertical().stretch();
        this.fields.column(2).vertical().stretch();

        UIButton mode = new UIButton(modeLabel(rule.getMode()), null);
        UIButton op = new UIButton(this.currentOpLabel(), null);

        this.opButton = op;
        this.modeButton = mode;
        UIIcon up = new UIIcon(Icons.MOVE_UP, (b) -> this.move.accept(-1));
        UIIcon down = new UIIcon(Icons.MOVE_DOWN, (b) -> this.move.accept(1));
        UIIcon delete = new UIIcon(Icons.REMOVE, (b) -> this.remove.run());
        UIButton target = new UIButton(this.targetLabel(), null);
        UIToggle stop = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_STOP, rule.stop.get(), (b) ->
        {
            this.markUndo.run();
            rule.stop.set(b.getValue());
        });
        UIToggle active = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_ACTIVE, rule.enabled.get(), (b) ->
        {
            this.markUndo.run();
            rule.enabled.set(b.getValue());
        });

        mode.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MODE_TOOLTIP);
        op.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_OP_TOOLTIP);
        stop.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_STOP_TOOLTIP);
        up.tooltip(UIKeys.FORMS_EDITOR_CONTEXT_MOVE_UP);
        down.tooltip(UIKeys.FORMS_EDITOR_CONTEXT_MOVE_DOWN);
        delete.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_REMOVE);
        mode.callback = (b) ->
        {
            this.markUndo.run();
            rule.mode.set(this.nextMode(rule.getMode()).id);
            mode.label = modeLabel(rule.getMode());
            this.rebuildFields();
        };
        op.callback = (b) ->
        {
            this.markUndo.run();

            if (rule.isSetTarget())
            {
                rule.setSetOp(rule.getSetOp().next());
            }
            else
            {
                rule.setOp(VariableRule.nextOp(rule.getOp()));
            }

            op.label = this.currentOpLabel();
        };
        target.callback = (b) -> this.pickTarget(target);

        up.w(20);
        down.w(20);
        delete.w(20);
        this.add(UI.row(4, mode, op, up, down, delete));
        this.add(target);
        this.add(UI.row(4, stop, active));
        this.add(this.fields);
        this.rebuildFields();
    }

    private static IKey modeLabel(RuleMode mode)
    {
        switch (mode)
        {
            case EVEN_ODD:
                return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MODE_EVEN_ODD;
            case RANGE:
                return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MODE_RANGE;
            case CURVE:
                return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MODE_CURVE;
            case PATTERN:
                return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MODE_PATTERN;
            case RANDOM:
                return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MODE_RANDOM;
            case EXPRESSION:
                return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MODE_EXPRESSION;
            default:
                return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MODE_EVERY_N;
        }
    }

    private IKey currentOpLabel()
    {
        if (this.rule.isSetTarget())
        {
            switch (this.rule.getSetOp())
            {
                case ADD:
                    return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_OP_ADD;
                case REMOVE:
                    return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_OP_REMOVE;
                default:
                    return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_OP_SET;
            }
        }

        return opLabel(this.rule.getOp());
    }

    private static IKey opLabel(OverrideOp op)
    {
        switch (op)
        {
            case ADD:
                return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_OP_ADD;
            case MULTIPLY:
                return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_OP_MULTIPLY;
            case MIN:
                return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_OP_MIN;
            case MAX:
                return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_OP_MAX;
            default:
                return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_OP_SET;
        }
    }

    private IKey targetLabel()
    {
        if (!this.rule.hasTarget())
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_TARGET_PICK;
        }

        ModifierRuleTargets.LimbMatch limb = ModifierRuleTargets.matchLimb(this.find(this.rule.targetModifier.get()), this.rule.targetParam.get());

        if (limb != null)
        {
            /* A limb variable is valid while its modifier is in the host and the form still has the bone. */
            return ModifierRuleTargets.isLimbTarget(this.host.get(), this.rule.targetModifier.get(), this.rule.targetParam.get(), this.bones.get())
                ? this.describeLimb(this.find(this.rule.targetModifier.get()), limb)
                : UIKeys.FORMS_EDITORS_MODIFIERS_RULES_TARGET_MISSING;
        }

        ModifierRuleTargets.BindingMatch binding = ModifierRuleTargets.matchBinding(this.find(this.rule.targetModifier.get()), this.rule.targetParam.get());

        if (binding != null)
        {
            /* A binding variable is valid while its binding is on the modifier and still selects what it names. */
            return ModifierRuleTargets.isBindingTarget(this.host.get(), this.rule.targetModifier.get(), this.rule.targetParam.get())
                ? this.describeBinding(this.find(this.rule.targetModifier.get()), binding)
                : UIKeys.FORMS_EDITORS_MODIFIERS_RULES_TARGET_MISSING;
        }

        for (ModifierRuleTargets.Target target : ModifierRuleTargets.list(this.host.get()))
        {
            if (target.modifierId().equals(this.rule.targetModifier.get()) && target.paramId().equals(this.rule.targetParam.get()))
            {
                return this.describe(target, this.host.get().indexOf(this.find(target.modifierId())) + 1);
            }
        }

        return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_TARGET_MISSING;
    }

    private Modifier find(String instanceId)
    {
        for (Modifier modifier : this.host.get())
        {
            if (modifier.instanceId.get().equals(instanceId))
            {
                return modifier;
            }
        }

        return null;
    }

    private IKey describe(ModifierRuleTargets.Target target, int position)
    {
        Modifier modifier = this.find(target.modifierId());
        IModifierClientDescriptor descriptor = modifier == null ? null : ModifierClientDescriptors.INSTANCE.get(modifier.getType());
        IKey type = descriptor == null ? IKey.constant(String.valueOf(position)) : descriptor.getDisplayName();
        IKey param;

        if (target.isSet())
        {
            param = UIKeys.FORMS_EDITORS_MODIFIERS_RULES_TARGET_BONES;
        }
        else if (target.instance())
        {
            IModifierType modifierType = ModifierRegistry.INSTANCE.get(modifier.getType());
            ExposedVariable variable = ExposedVariableRegistry.INSTANCE.find(modifierType, target.paramId());

            param = variable == null ? IKey.constant(target.paramId()) : L10n.lang(variable.nameKey());
        }
        else
        {
            param = descriptor == null ? IKey.constant(target.paramId()) : descriptor.getAnimatableParamLabel(target.paramId());
        }

        return UIKeys.FILM_MODIFIERS_TRACK_PARAM.format(type, param);
    }

    private IKey describeLimb(Modifier modifier, ModifierRuleTargets.LimbMatch limb)
    {
        IModifierClientDescriptor descriptor = modifier == null ? null : ModifierClientDescriptors.INSTANCE.get(modifier.getType());
        IKey type = descriptor == null ? IKey.constant("?") : descriptor.getDisplayName();
        IKey channel = L10n.lang(limb.variable().nameKey());
        String bone = limb.id().chain().isEmpty() ? limb.id().bone() : String.join("/", limb.id().chain()) + "/" + limb.id().bone();

        return UIKeys.FILM_MODIFIERS_TRACK_PARAM.format(type, IKey.constant(bone + " \u00b7 " + channel.get()));
    }

    private static String bindingName(ModifierReplayBinding binding)
    {
        String path = binding.targetPath.get();

        return path == null || path.isEmpty() ? binding.bindingId.get() : path;
    }

    /** What a binding variable is about, named as the Bindings tracks of the timeline name them. */
    private IKey bindingVariableLabel(Modifier modifier, ModifierReplayBinding binding, BindingVariableId id)
    {
        IModifierClientDescriptor descriptor = modifier == null ? null : ModifierClientDescriptors.INSTANCE.get(modifier.getType());
        IKey param = descriptor == null ? IKey.constant(id.param()) : descriptor.getAnimatableParamLabel(id.param());
        IKey weight = UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CHANNEL_WEIGHT;

        switch (id.kind())
        {
            case EXTRA:
                return param;
            case BONE_EXTRA:
                return IKey.constant(id.leaf() + " \u00b7 " + param.get());
            case CHANNEL_WEIGHT:
                return UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_WEIGHT.format(
                    IKey.constant("*".equals(id.leaf()) ? bindingName(binding) : id.leaf()), weight
                );
            default:
                return UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_WEIGHT.format(IKey.constant(id.leaf()), weight);
        }
    }

    private IKey describeBinding(Modifier modifier, ModifierRuleTargets.BindingMatch match)
    {
        IModifierClientDescriptor descriptor = modifier == null ? null : ModifierClientDescriptors.INSTANCE.get(modifier.getType());
        IKey type = descriptor == null ? IKey.constant("?") : descriptor.getDisplayName();
        String label = bindingName(match.binding()) + " \u203a " + this.bindingVariableLabel(modifier, match.binding(), match.id()).get();

        return UIKeys.FILM_MODIFIERS_TRACK_PARAM.format(type, IKey.constant(label));
    }

    /** Second and third step of a binding target: the binding, then what it exposes. */
    private void pickBinding(UIButton button, Modifier modifier)
    {
        UIContext context = this.getContext();
        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        if (context == null || type == null)
        {
            return;
        }

        List<ModifierReplayBinding> bindings = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
        {
            if (!ModifierBindingVariables.of(type, binding).isEmpty())
            {
                bindings.add(binding);
                labels.add((bindings.size()) + ". " + bindingName(binding));
            }
        }

        UIListOverlayPanel bindingPanel = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_BINDING_TITLE, (picked) ->
        {
            int bindingIndex = labels.indexOf(picked);

            if (bindingIndex < 0)
            {
                return;
            }

            ModifierReplayBinding binding = bindings.get(bindingIndex);
            List<BindingVariableId> variables = ModifierBindingVariables.of(type, binding);
            List<String> names = new ArrayList<>();

            for (int i = 0; i < variables.size(); i++)
            {
                names.add((i + 1) + ". " + this.bindingVariableLabel(modifier, binding, variables.get(i)).get());
            }

            UIListOverlayPanel variablePanel = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_BINDING_VARIABLE_TITLE, (variable) ->
            {
                int index = names.indexOf(variable);

                if (index >= 0)
                {
                    this.markUndo.run();
                    this.rule.targetModifier.set(modifier.instanceId.get());
                    this.rule.targetParam.set(variables.get(index).id());
                    this.rule.op.set(this.rule.getOp().name().toLowerCase(Locale.ROOT));
                    button.label = this.targetLabel();
                    this.opButton.label = this.currentOpLabel();
                    this.rebuildFields();
                }
            });

            variablePanel.addValues(names);
            UIOverlay.addOverlay(context, variablePanel, 260, 0.6F);
        });

        bindingPanel.addValues(labels);
        UIOverlay.addOverlay(context, bindingPanel, 260, 0.6F);
    }

    /** Second and third step of a limb target: the bone, then the parameter (skipped when the family has only one). */
    private void pickLimb(UIButton button, Modifier modifier)
    {
        UIContext context = this.getContext();
        List<String> bones = this.bones.get();
        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        if (context == null || bones.isEmpty() || type == null)
        {
            return;
        }

        List<ExposedVariable> params = new ArrayList<>();

        for (ExposedVariableFamily family : type.getVariableFamilies())
        {
            params.addAll(family.params());
        }

        if (params.isEmpty())
        {
            return;
        }

        UIListOverlayPanel bonePanel = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_LIMB_BONE_TITLE, (bone) ->
        {
            if (params.size() == 1)
            {
                this.setLimbTarget(button, modifier, bone, params.get(0));

                return;
            }

            List<String> labels = new ArrayList<>();

            for (ExposedVariable param : params)
            {
                labels.add(L10n.lang(param.nameKey()).get());
            }

            UIListOverlayPanel channelPanel = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_LIMB_CHANNEL_TITLE, (picked) ->
            {
                int index = labels.indexOf(picked);

                if (index >= 0)
                {
                    this.setLimbTarget(button, modifier, bone, params.get(index));
                }
            });

            channelPanel.addValues(labels);
            UIOverlay.addOverlay(context, channelPanel, 220, 0.6F);
        });

        bonePanel.addValues(new ArrayList<>(bones));
        UIOverlay.addOverlay(context, bonePanel, 220, 0.6F);
    }

    private void setLimbTarget(UIButton button, Modifier modifier, String bone, ExposedVariable param)
    {
        this.markUndo.run();
        this.rule.targetModifier.set(modifier.instanceId.get());
        this.rule.targetParam.set(LimbVariableId.id(List.of(), bone, param.id()));
        this.rule.op.set(this.rule.getOp().name().toLowerCase(Locale.ROOT));
        button.label = this.targetLabel();
        this.opButton.label = this.currentOpLabel();
        this.rebuildFields();
    }

    private void pickTarget(UIButton button)
    {
        UIContext context = this.getContext();
        List<ModifierRuleTargets.Target> targets = ModifierRuleTargets.list(this.host.get());
        List<Modifier> limbOwners = this.bones.get().isEmpty() ? List.of() : ModifierRuleTargets.limbModifiers(this.host.get());
        List<Modifier> bindingOwners = ModifierRuleTargets.bindingModifiers(this.host.get());

        if (context == null || (targets.isEmpty() && limbOwners.isEmpty() && bindingOwners.isEmpty()))
        {
            return;
        }

        List<String> labels = new ArrayList<>();

        for (int i = 0; i < targets.size(); i++)
        {
            ModifierRuleTargets.Target target = targets.get(i);

            labels.add((i + 1) + ". " + this.describe(target, this.host.get().indexOf(this.find(target.modifierId())) + 1).get());
        }

        List<String> limbLabels = new ArrayList<>();

        for (Modifier owner : limbOwners)
        {
            IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(owner.getType());
            IKey type = descriptor == null ? IKey.constant("?") : descriptor.getDisplayName();
            String label = (labels.size() + limbLabels.size() + 1) + ". " + UIKeys.FORMS_EDITORS_MODIFIERS_RULES_TARGET_LIMBS.format(type).get();

            limbLabels.add(label);
        }

        labels.addAll(limbLabels);

        for (Modifier owner : bindingOwners)
        {
            IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(owner.getType());
            IKey type = descriptor == null ? IKey.constant("?") : descriptor.getDisplayName();

            labels.add((labels.size() + 1) + ". " + UIKeys.FORMS_EDITORS_MODIFIERS_RULES_TARGET_BINDINGS.format(type).get());
        }

        UIListOverlayPanel panel = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_TARGET_TITLE, (picked) ->
        {
            int index = labels.indexOf(picked);

            if (index < 0)
            {
                return;
            }

            if (index >= targets.size() + limbOwners.size())
            {
                this.pickBinding(button, bindingOwners.get(index - targets.size() - limbOwners.size()));

                return;
            }

            if (index >= targets.size())
            {
                this.pickLimb(button, limbOwners.get(index - targets.size()));

                return;
            }

            this.markUndo.run();
            this.rule.targetModifier.set(targets.get(index).modifierId());
            this.rule.targetParam.set(targets.get(index).paramId());
            button.label = this.targetLabel();
            this.rule.op.set(targets.get(index).isSet() ? this.rule.getSetOp().id() : this.rule.getOp().name().toLowerCase(Locale.ROOT));
            this.opButton.label = this.currentOpLabel();
            this.ensureMode();
            this.rebuildFields();
        });

        panel.addValues(labels);
        UIOverlay.addOverlay(context, panel, 260, 0.6F);
    }

    /** The type of the current target; a number when it cannot be told (a missing target, a limb variable). */
    private ValueType targetType()
    {
        if (this.rule.isSetTarget())
        {
            return ValueType.SET;
        }

        Modifier owner = this.find(this.rule.targetModifier.get());

        if (ModifierRuleTargets.matchLimb(owner, this.rule.targetParam.get()) != null || ModifierRuleTargets.matchBinding(owner, this.rule.targetParam.get()) != null)
        {
            return ValueType.FLOAT;
        }

        ValueType type = ModifierRuleTargets.typeOfTarget(this.find(this.rule.targetModifier.get()), this.rule.targetParam.get());

        return type == null ? ValueType.FLOAT : type;
    }

    /** Whether a mode makes sense for a target of this type: no curve or random between booleans, options or colors, and no number for a color. */
    private static boolean supports(RuleMode mode, ValueType type)
    {
        switch (type)
        {
            case COLOR:
                return mode == RuleMode.EVERY_N || mode == RuleMode.EVEN_ODD || mode == RuleMode.RANGE;
            case BOOL:
            case ENUM:
                return mode != RuleMode.CURVE && mode != RuleMode.RANDOM;
            default:
                return true;
        }
    }

    private RuleMode nextMode(RuleMode mode)
    {
        ValueType type = this.targetType();
        RuleMode next = mode.next();

        while (!supports(next, type) && next != mode)
        {
            next = next.next();
        }

        return next;
    }

    /** After the target changed: a mode the new type does not support gives way to the first one. */
    private void ensureMode()
    {
        if (!supports(this.rule.getMode(), this.targetType()))
        {
            this.rule.mode.set(RuleMode.EVERY_N.id);
            this.modeButton.label = modeLabel(this.rule.getMode());
        }
    }

    /** The fixed value of a rule, as the input its target type needs: a toggle, an integer, a number, an option or a color. */
    private UIElement value()
    {
        ValueType type = this.targetType();

        switch (type)
        {
            case SET:
                return new UIElement();
            case COLOR:
            {
                UIColor color = new UIColor((c) ->
                {
                    this.markUndo.run();
                    this.rule.colorValue.set(c);
                }).withAlpha();

                color.setColor(this.rule.colorValue.get());

                return UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_VALUE, color);
            }
            default:
                return this.typed(type, this.rule.value.get(), (v) -> this.rule.value.set(v));
        }
    }

    /**
     * The input of a number-like type: a toggle (0 or 1), an integer, an option of an enum (its index) or a number.
     *
     * @param write receives the value the user chose
     */
    private UIElement typed(ValueType type, float current, Consumer<Float> write)
    {
        switch (type)
        {
            case BOOL:
                return new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_VALUE, current != 0F, (b) ->
                {
                    this.markUndo.run();
                    write.accept(b.getValue() ? 1F : 0F);
                });
            case INT:
            {
                UITrackpad trackpad = new UITrackpad((v) ->
                {
                    this.markUndo.run();
                    write.accept(v.floatValue());
                });

                trackpad.integer();
                trackpad.setValue(Math.round(current));

                return UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_VALUE, trackpad);
            }
            case ENUM:
                return this.optionPicker(current, write);
            default:
                return this.number(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_VALUE, current, (v) -> write.accept(v.floatValue()));
        }
    }

    /**
     * The value of an Expression rule: a formula, except for a boolean, an integer or an enum target whose formula is a plain whole
     * number, which is shown as the input of its type. A button switches between the two (going to the input replaces the formula).
     */
    private UIElement expressionValue()
    {
        ValueType type = this.targetType();
        String text = this.rule.expression.get().trim();
        boolean numberLike = type == ValueType.BOOL || type == ValueType.INT || type == ValueType.ENUM;

        if (!numberLike)
        {
            return this.text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_VALUE, this.rule.expression, true);
        }

        boolean literal = !this.formulaShown && text.matches("-?\\d+");
        UIElement field = literal
            ? this.typed(type, Float.parseFloat(text), (v) -> this.rule.expression.set(String.valueOf(Math.round(v))))
            : this.text(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_VALUE, this.rule.expression, true);
        UIIcon switcher = new UIIcon(Icons.CODE, (b) ->
        {
            if (literal)
            {
                this.formulaShown = true;
            }
            else
            {
                this.markUndo.run();
                this.formulaShown = false;

                if (!this.rule.expression.get().trim().matches("-?\\d+"))
                {
                    this.rule.expression.set("0");
                }
            }

            this.rebuildFields();
        });

        switcher.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MODE_EXPRESSION);
        switcher.w(20);

        return UI.row(4, field, switcher);
    }

    /** A button that opens the list of options of an enum target; {@code write} receives the index. */
    private UIElement optionPicker(float current, Consumer<Float> write)
    {
        Modifier owner = this.find(this.rule.targetModifier.get());
        List<String> options = ModifierRuleTargets.optionsOfTarget(owner, this.rule.targetParam.get());
        IModifierType type = owner == null ? null : ModifierRegistry.INSTANCE.get(owner.getType());
        ExposedVariable variable = type == null ? null : ExposedVariableRegistry.INSTANCE.find(type, this.rule.targetParam.get());
        List<String> labels = new ArrayList<>();

        for (String option : options)
        {
            labels.add(variable == null ? option : L10n.lang(variable.nameKey() + "." + option).get());
        }

        if (labels.isEmpty())
        {
            return this.number(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_VALUE, current, (v) -> write.accept(v.floatValue()));
        }

        int index = Math.max(0, Math.min(labels.size() - 1, Math.round(current)));
        UIButton button = new UIButton(IKey.constant(labels.get(index)), null);

        button.callback = (b) ->
        {
            UIContext context = this.getContext();

            if (context == null)
            {
                return;
            }

            UIListOverlayPanel panel = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_VALUE, (picked) ->
            {
                int chosen = labels.indexOf(picked);

                if (chosen >= 0)
                {
                    this.markUndo.run();
                    write.accept((float) chosen);
                    button.label = IKey.constant(labels.get(chosen));
                }
            });

            panel.addValues(labels);
            UIOverlay.addOverlay(context, panel, 220, 0.6F);
        };

        return UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_VALUE, button);
    }

    private void rebuildFields()
    {
        this.fields.removeAll();

        switch (this.rule.getMode())
        {
            case EVERY_N:
                this.fields.add(this.integer(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_N, this.rule.n.get(), 1, (v) -> this.rule.n.set(v)));
                this.fields.add(this.integer(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_OFFSET, this.rule.offset.get(), 0, (v) -> this.rule.offset.set(v)));
                this.fields.add(this.value());
                break;
            case EVEN_ODD:
                UIButton parity = new UIButton(parityLabel(), null);

                parity.callback = (b) ->
                {
                    this.markUndo.run();
                    this.rule.parity.set("even".equals(this.rule.parity.get()) ? "odd" : "even");
                    parity.label = parityLabel();
                };
                this.fields.add(parity);
                this.fields.add(this.value());
                break;
            case RANGE:
                this.fields.add(this.integer(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_FROM, this.rule.from.get(), 0, (v) -> this.rule.from.set(v)));
                this.fields.add(this.integer(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_TO, this.rule.to.get(), 0, (v) -> this.rule.to.set(v)));
                this.fields.add(this.value());
                break;
            case CURVE:
                this.fields.add(this.interpolationButton());
                this.fields.add(this.number(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_FROM_VALUE, this.rule.fromValue.get(), (v) -> this.rule.fromValue.set(v.floatValue())));
                this.fields.add(this.number(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_TO_VALUE, this.rule.toValue.get(), (v) -> this.rule.toValue.set(v.floatValue())));
                break;
            case PATTERN:
                this.fields.add(this.text(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MODE_PATTERN, this.rule.pattern, false));
                break;
            case RANDOM:
                this.fields.add(this.number(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MIN, this.rule.min.get(), (v) -> this.rule.min.set(v.floatValue())));
                this.fields.add(this.number(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MAX, this.rule.max.get(), (v) -> this.rule.max.set(v.floatValue())));
                this.fields.add(this.integer(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_SEED, this.rule.seed.get(), Integer.MIN_VALUE, (v) -> this.rule.seed.set(v)));
                break;
            default:
                this.fields.add(this.text(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_CONDITION, this.rule.condition, true));
                this.fields.add(this.expressionValue());
                break;
        }

        if (this.rule.isSetTarget())
        {
            this.fields.add(this.bones());
        }

        this.relayout.run();
    }

    private UIElement bones()
    {
        UITextbox box = new UITextbox(1024, null);

        box.setText(this.rule.limbs.get());
        this.colorBones(box, this.rule.limbs.get());
        box.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_BONES_TOOLTIP);
        box.callback = (text) ->
        {
            this.markUndo.run();
            this.rule.limbs.set(text);
            this.colorBones(box, text);
        };

        return UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_TARGET_BONES, box);
    }

    private void colorBones(UITextbox box, String text)
    {
        boolean valid = true;

        for (String id : text.split(","))
        {
            if (!id.trim().isEmpty() && LimbTarget.parse(id.trim()) == null)
            {
                valid = false;
            }
        }

        box.setColor(valid ? Colors.WHITE : Colors.RED, true);
    }

    private IKey parityLabel()
    {
        return "even".equals(this.rule.parity.get())
            ? UIKeys.FORMS_EDITORS_MODIFIERS_RULES_PARITY_EVEN
            : UIKeys.FORMS_EDITORS_MODIFIERS_RULES_PARITY_ODD;
    }

    private UIElement interpolationButton()
    {
        UIButton button = new UIButton(IKey.constant(this.rule.interpolation.get()), null);

        button.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_INTERPOLATION);
        button.callback = (b) ->
        {
            UIContext context = this.getContext();

            if (context == null)
            {
                return;
            }

            UIListOverlayPanel panel = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_INTERPOLATION, (picked) ->
            {
                this.markUndo.run();
                this.rule.interpolation.set(picked);
                button.label = IKey.constant(picked);
            });

            panel.addValues(new ArrayList<>(Interpolations.MAP.keySet()));
            UIOverlay.addOverlay(context, panel, 220, 0.6F);
        };

        return button;
    }

    private UIElement number(IKey label, double value, Consumer<Double> write)
    {
        if (this.rule.isSetTarget() && label == UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_VALUE)
        {
            return new UIElement();
        }

        UITrackpad trackpad = new UITrackpad((v) ->
        {
            this.markUndo.run();
            write.accept(v);
        });

        trackpad.setValue(value);

        return UI.labelRow(label, trackpad);
    }

    private UIElement integer(IKey label, int value, int min, IntConsumer write)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            this.markUndo.run();
            write.accept(v.intValue());
        });

        trackpad.integer();
        trackpad.limit(min, Integer.MAX_VALUE, true);
        trackpad.setValue(value);

        return UI.labelRow(label, trackpad);
    }

    private UIElement text(IKey label, ValueString value, boolean formula)
    {
        if (this.rule.isSetTarget() && label == UIKeys.FORMS_EDITORS_MODIFIERS_VARIABLES_VALUE)
        {
            return new UIElement();
        }

        UITextbox box = new UITextbox(256, null);

        box.setText(value.get());
        this.colorText(box, value.get(), formula);
        box.callback = (text) ->
        {
            this.markUndo.run();
            value.set(text);
            this.colorText(box, text, formula);
        };

        return UI.labelRow(label, box);
    }

    private void colorText(UITextbox box, String text, boolean formula)
    {
        boolean valid = formula
            ? this.owner.validateFormula(text, this.host.get()) == null
            : VariablesModifier.isValidPattern(text);

        box.setColor(valid ? Colors.WHITE : Colors.RED, true);
        box.tooltip(valid
            ? IKey.EMPTY
            : (formula ? UIKeys.FORMS_EDITORS_MODIFIERS_RULES_INVALID_EXPRESSION : UIKeys.FORMS_EDITORS_MODIFIERS_RULES_INVALID_PATTERN));
    }
}
