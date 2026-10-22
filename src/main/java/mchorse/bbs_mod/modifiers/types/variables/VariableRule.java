package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.overrides.OverrideOp;
import mchorse.bbs_mod.modifiers.overrides.SetOp;
import mchorse.bbs_mod.modifiers.trail.TrailVariables;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * One rule of a {@link VariablesModifier}: in the mode's condition, apply an
 * operation with a value to one target (a parameter of a modifier of the
 * stack, or an instance variable of a generator). Rules run top to bottom and
 * accumulate; a rule with {@link #stop} set ends the chain for its target when
 * it matches. Only the fields of the active {@link #mode} matter; the rest keep
 * their values so switching modes does not lose them.
 */
public class VariableRule extends ValueGroup
{
    public final ValueString ruleId = new ValueString("rule_id", UUID.randomUUID().toString());
    public final ValueBoolean enabled = new ValueBoolean("enabled", true);
    public final ValueString mode = new ValueString("mode", RuleMode.EVERY_N.id);
    /** Instance id of the modifier that owns the target. */
    public final ValueString targetModifier = new ValueString("target_modifier", "");
    /** Parameter id, or instance variable id of a generator. */
    public final ValueString targetParam = new ValueString("target_param", "");
    public final ValueString op = new ValueString("op", OverrideOp.SET.name().toLowerCase(Locale.ROOT));
    /** Stop here if it matches: later rules are skipped for this target. */
    public final ValueBoolean stop = new ValueBoolean("stop", false);

    public final ValueFloat value = new ValueFloat("value", 1F);
    /** The value of a rule over a color target, as a packed ARGB (a float cannot hold it exactly); opaque white by default. */
    public final ValueInt colorValue = new ValueInt("color_value", 0xFFFFFFFF);
    public final ValueInt n = new ValueInt("n", 2);
    public final ValueInt offset = new ValueInt("offset", 0);
    /** {@code even} or {@code odd}. */
    public final ValueString parity = new ValueString("parity", "even");
    public final ValueInt from = new ValueInt("from", 0);
    public final ValueInt to = new ValueInt("to", 0);
    /** Interpolation key of {@code mchorse.bbs_mod.utils.interps.Interpolations}. */
    public final ValueString interpolation = new ValueString("interpolation", "linear");
    public final ValueFloat fromValue = new ValueFloat("from_value", 0F);
    public final ValueFloat toValue = new ValueFloat("to_value", 1F);
    /** Comma separated numbers. */
    public final ValueString pattern = new ValueString("pattern", "1, 0");
    public final ValueFloat min = new ValueFloat("min", 0F);
    public final ValueFloat max = new ValueFloat("max", 1F);
    public final ValueInt seed = new ValueInt("seed", 0);
    /** Comma separated bone target ids (for rules that write a set). */
    public final ValueString limbs = new ValueString("limbs", "");
    public final ValueString condition = new ValueString("condition", "1");
    public final ValueString expression = new ValueString("expression", "1");

    public VariableRule(String id)
    {
        super(id);

        this.add(this.ruleId);
        this.add(this.enabled);
        this.add(this.mode);
        this.add(this.targetModifier);
        this.add(this.targetParam);
        this.add(this.op);
        this.add(this.stop);
        this.add(this.value);
        this.add(this.colorValue);
        this.add(this.n);
        this.add(this.offset);
        this.add(this.parity);
        this.add(this.from);
        this.add(this.to);
        this.add(this.interpolation);
        this.add(this.fromValue);
        this.add(this.toValue);
        this.add(this.pattern);
        this.add(this.min);
        this.add(this.max);
        this.add(this.seed);
        this.add(this.limbs);
        this.add(this.condition);
        this.add(this.expression);
    }

    public VariableRule()
    {
        this("");
    }

    public RuleMode getMode()
    {
        return RuleMode.fromId(this.mode.get());
    }

    public OverrideOp getOp()
    {
        try
        {
            return OverrideOp.valueOf(this.op.get().toUpperCase(Locale.ROOT));
        }
        catch (IllegalArgumentException e)
        {
            return OverrideOp.SET;
        }
    }

    public void setOp(OverrideOp op)
    {
        this.op.set(op.name().toLowerCase(Locale.ROOT));
    }

    /** Next operation in the cycle set, add, multiply, min, max. */
    public static OverrideOp nextOp(OverrideOp op)
    {
        OverrideOp[] all = OverrideOp.values();

        return all[(op.ordinal() + 1) % all.length];
    }

    public SetOp getSetOp()
    {
        return SetOp.fromId(this.op.get());
    }

    public void setSetOp(SetOp op)
    {
        this.op.set(op.id());
    }

    /** Whether the rule writes the bone set of its target modifier. */
    public boolean isSetTarget()
    {
        return ModifierTargetWeights.TARGETS_PARAM.equals(this.targetParam.get());
    }

    /** The bone ids of {@link #limbs}. */
    public Set<String> getLimbSet()
    {
        Set<String> set = new LinkedHashSet<>();

        for (String part : this.limbs.get().split(","))
        {
            String id = part.trim();

            if (!id.isEmpty())
            {
                set.add(id);
            }
        }

        return set;
    }

    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        /* Rules saved before the transform variables were grouped keep working. */
        this.targetParam.set(TrailVariables.migrate(this.targetParam.get()));
    }

    public boolean hasTarget()
    {
        return !this.targetModifier.get().isEmpty() && !this.targetParam.get().isEmpty();
    }

    public void regenerateRuleId()
    {
        this.ruleId.set(UUID.randomUUID().toString());
    }
}
