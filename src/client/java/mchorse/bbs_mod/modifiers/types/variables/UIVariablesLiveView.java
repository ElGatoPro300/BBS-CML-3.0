package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.Locale;

/**
 * Live values of one Variables modifier at the playhead: the instance context
 * (the root instance until generators exist), every visible variable and what
 * each rule did (applies with its value, does not apply, stopped, no target,
 * inactive). Recomputed once per frame while it is on screen.
 */
public class UIVariablesLiveView extends UIElement
{
    /** Where the viewer reads the host from; evaluated every frame. */
    public interface Source
    {
        VariablesModifier modifier();

        List<Modifier> host();

        ModifierKeyframeMaps maps();

        ModifierKeyframeContext keyContext();

        float tick();
    }

    private final Source source;
    private ModifierRuleEvaluator.Trace trace;
    private float tick;
    private int builtFor = -1;

    public UIVariablesLiveView(Source source)
    {
        super();

        this.source = source;
        this.column(1).vertical().stretch();
    }

    /** Rebuilds the lines (call when variables or rules are added or removed). */
    public void rebuild()
    {
        this.removeAll();

        VariablesModifier modifier = this.source.modifier();

        if (modifier == null)
        {
            return;
        }

        int gray = Colors.setA(Colors.WHITE, 0.6F);

        this.add(new UIText().text(UIKeys.FORMS_EDITORS_MODIFIERS_LIVE_TITLE).color(Colors.WHITE, true));
        this.add(new UIText().text(() -> this.contextLine().get()).color(gray, true).updates());

        for (int i = 0; i < modifier.variables.size(); i++)
        {
            int index = i;

            this.add(new UIText().text(() -> this.variableLine(index).get()).color(gray, true).updates());
        }

        for (int i = 0; i < modifier.rules.size(); i++)
        {
            int index = i;

            this.add(new UIText().text(() -> this.ruleLine(index).get()).color(gray, true).updates());
        }

        this.builtFor = modifier.variables.size() * 1000 + modifier.rules.size();
    }

    @Override
    public void render(UIContext context)
    {
        VariablesModifier modifier = this.source.modifier();

        if (modifier != null)
        {
            if (this.builtFor != modifier.variables.size() * 1000 + modifier.rules.size())
            {
                this.rebuild();
                this.getParentContainer().resize();
            }

            this.tick = this.source.tick();
            this.trace = ModifierRuleEvaluator.trace(
                modifier,
                this.source.host(),
                InstanceContext.ROOT,
                this.source.keyContext(),
                this.source.maps(),
                this.tick
            );
        }

        super.render(context);
    }

    private IKey contextLine()
    {
        return UIKeys.FORMS_EDITORS_MODIFIERS_LIVE_CONTEXT.format(number(0D), number(1D), number(0D), number(this.tick));
    }

    private IKey variableLine(int index)
    {
        VariablesModifier modifier = this.source.modifier();

        if (this.trace == null || modifier == null || index >= modifier.variables.size())
        {
            return IKey.EMPTY;
        }

        String name = modifier.variables.getAllTyped().get(index).name.get();
        Double value = this.trace.variables().get("var." + name);

        return IKey.constant("var." + name + " = " + (value == null ? "?" : number(value)));
    }

    private IKey ruleLine(int index)
    {
        if (this.trace == null || index >= this.trace.rules().size())
        {
            return IKey.EMPTY;
        }

        ModifierRuleEvaluator.RuleTrace rule = this.trace.rules().get(index);
        String position = String.valueOf(index + 1);

        switch (rule.status())
        {
            case MATCH:
                return UIKeys.FORMS_EDITORS_MODIFIERS_LIVE_RULE_MATCH.format(position, number(rule.value()));
            case NO_MATCH:
                return UIKeys.FORMS_EDITORS_MODIFIERS_LIVE_RULE_NO_MATCH.format(position);
            case STOPPED:
                return UIKeys.FORMS_EDITORS_MODIFIERS_LIVE_RULE_STOPPED.format(position);
            case NO_TARGET:
                return UIKeys.FORMS_EDITORS_MODIFIERS_LIVE_RULE_NO_TARGET.format(position);
            default:
                return UIKeys.FORMS_EDITORS_MODIFIERS_LIVE_RULE_INACTIVE.format(position);
        }
    }

    private static String number(double value)
    {
        String text = String.format(Locale.ROOT, "%.3f", value);

        text = text.contains(".") ? text.replaceAll("0+$", "").replaceAll("\\.$", "") : text;

        return text.isEmpty() || "-0".equals(text) ? "0" : text;
    }
}
