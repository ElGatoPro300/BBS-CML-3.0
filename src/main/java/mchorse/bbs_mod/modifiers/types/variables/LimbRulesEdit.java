package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Gives some limbs of a modifier values of their own: it chooses them as its targets, and makes the variables and the rules that write those values. It reads
 * back what it made, so it can be changed later, and leaves the rules of the author alone. Zero-UI.
 *
 * <p>What is asked for is the whole of it: a limb or a value that is not there any more is taken out.</p>
 */
public final class LimbRulesEdit
{
    private final Modifier target;
    private final List<Modifier> host;
    private final ModifierKeyframeMaps maps;
    private final RuleVariables variables;
    private final List<LimbRule> rules;
    /** The modifier the values are in, or {@code null} when there are none yet. */
    private final VariablesModifier owner;

    /**
     * @param target the modifier; it does not have to be in a stack yet
     * @param host   every modifier that runs with it
     * @param maps   the keys of the host, or {@code null} without them
     */
    public LimbRulesEdit(Modifier target, List<Modifier> host, ModifierKeyframeMaps maps)
    {
        this.target = target;
        this.host = host;
        this.maps = maps;
        this.variables = new RuleVariables(host, maps);
        this.rules = LimbRule.of(target, host);
        this.owner = this.rules.isEmpty() ? null : this.rules.get(0).owner();
    }

    /** @return the limbs it acts on: the stored ones and the ones that are keyed */
    public Set<String> limbs()
    {
        return new ModifierLimbChoice(this.target, this.maps).limbs();
    }

    /** @return the values some limb has of its own */
    public Set<String> params()
    {
        Set<String> params = new LinkedHashSet<>();

        this.rules.forEach((rule) -> params.add(rule.param()));

        return params;
    }

    /** @return the names of the variables with keys that would be lost */
    public List<String> losses(Collection<String> limbs, Collection<String> params)
    {
        return this.variables.losses(this.leaving(limbs, params).stream().map(LimbRule::link).toList());
    }

    private List<LimbRule> leaving(Collection<String> limbs, Collection<String> params)
    {
        return this.rules.stream().filter((rule) -> !limbs.contains(rule.limb()) || !params.contains(rule.param())).toList();
    }

    /**
     * @param together one variable for the limbs that are new (the one the others share, if they do), instead of one for each. The ones that are there keep theirs
     * @return the Variables modifier the values are in, or {@code null} when there are none
     */
    public VariablesModifier apply(Collection<String> limbs, Collection<String> params, boolean together)
    {
        ModifierStack stack = this.target.getParent() instanceof ModifierStack parent ? parent : null;

        if (stack == null)
        {
            throw new IllegalStateException("the modifier has to be in a stack");
        }

        /* The whole stack is one change, so one undo takes all of it back */
        stack.preNotify(IValueListener.FLAG_UNMERGEABLE);

        try
        {
            new ModifierLimbChoice(this.target, this.maps).choose(limbs);

            List<LimbRule> leaving = this.leaving(limbs, params);

            this.variables.remove(leaving.stream().map(LimbRule::link).toList());
            this.rules.removeAll(leaving);

            VariablesModifier owner = this.add(stack, limbs, params, together);

            return owner != null && owner == this.owner && this.variables.clear(owner) ? null : owner;
        }
        finally
        {
            stack.postNotify(IValueListener.FLAG_UNMERGEABLE);
        }
    }

    /** @return the variable several limbs have for a value already, or {@code null} */
    private DeclaredVariable shared(String param)
    {
        Set<String> seen = new HashSet<>();

        for (LimbRule rule : this.rules)
        {
            if (rule.owner() == this.owner && rule.param().equals(param) && !seen.add(rule.variable().uid.get()))
            {
                return rule.variable();
            }
        }

        return null;
    }

    private VariablesModifier add(ModifierStack stack, Collection<String> limbs, Collection<String> params, boolean together)
    {
        VariablesModifier owner = this.owner;
        VariablesModifier made = null;

        for (String param : params)
        {
            DeclaredVariable shared = together ? this.shared(param) : null;

            for (String limb : limbs)
            {
                if (this.rules.stream().anyMatch((rule) -> rule.limb().equals(limb) && rule.param().equals(param)) || LimbRule.isByHand(this.target, this.host, limb, param))
                {
                    continue;
                }

                if (owner == null)
                {
                    owner = made = this.variables.make();
                }

                DeclaredVariable variable = shared == null ? this.declare(owner, together ? param : nameOf(limb) + "_" + param, param) : shared;

                shared = together ? variable : null;
                owner.rules.addRule(LimbRule.create(this.target, limb, param, variable));
            }
        }

        if (made != null)
        {
            stack.addModifier(stack.getAllTyped().indexOf(this.target) + 1, made);
        }

        return owner;
    }

    /** A variable that starts as the modifier is, with its keys too, so nothing changes until it does. */
    private DeclaredVariable declare(VariablesModifier owner, String wanted, String param)
    {
        BaseValue stored = this.target.get(param);
        float value = stored != null && stored.toData().isNumeric() ? stored.toData().asNumeric().floatValue() : 0F;

        return this.variables.declare(owner, wanted, value, ModifierKeyframePaths.path(this.target.instanceId.get(), param));
    }

    /** The name of a limb as a formula can have it, with the body parts it is in. */
    private static String nameOf(String limb)
    {
        LimbTarget target = LimbTarget.parse(limb);
        StringBuilder name = new StringBuilder();

        for (String part : target.getChain())
        {
            name.append("part").append(part).append('_');
        }

        String safe = name.append(target.isSelf() ? LimbTarget.SELF_SEGMENT : target.getBone()).toString().replaceAll("[^A-Za-z0-9_]", "_");

        /* A name in another alphabet leaves nothing to read */
        safe = safe.matches("_+") ? LimbTarget.LIMB_SEGMENT : safe;

        return Character.isDigit(safe.charAt(0)) ? "_" + safe : safe;
    }
}
