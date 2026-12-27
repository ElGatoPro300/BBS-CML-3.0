package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.instances.LimbVariableId;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.trail.TrailLimbVariable;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.types.variables.DeclaredVariable;
import mchorse.bbs_mod.modifiers.types.variables.LimbRule;
import mchorse.bbs_mod.modifiers.types.variables.ModifierLimbChoice;
import mchorse.bbs_mod.modifiers.types.variables.RuleLink;
import mchorse.bbs_mod.modifiers.types.variables.RuleShape;
import mchorse.bbs_mod.modifiers.types.variables.RuleVariables;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.settings.values.IValueListener;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The copies a smear had before it could leave its own: a Trail right above a Smear Frames, and the variables that move both. It reads back what was made, so it can be changed, and
 * leaves the rules of the author alone. Nothing says that they belong together but their rules and their place. Zero-UI.
 */
public final class SmearCopies
{
    /** In a rule the delay is how far behind each copy is. The one of the Trail itself is asked for with the original, whose index is 0. */
    private static final RuleShape DELAY = new RuleShape("max(var.index, 1) * var.", "");
    private static final RuleShape SCALE = new RuleShape("1 + (var.", " - 1) * var.t");
    private static final String WHOLE_SCALE = "transform.scale_";
    private static final int SCALE_KIND = TrailLimbVariable.KINDS.indexOf("scale");

    /** What can be animated, with the name of its variable. */
    public enum Value
    {
        STRENGTH("smear_strength"), SEPARATION("copy_separation"), OPACITY("last_copy_opacity"), SCALE("last_copy_scale");

        public final String variable;

        Value(String variable)
        {
            this.variable = variable;
        }
    }

    /**
     * All that is asked for.
     *
     * @param limbs  the target ids of the limbs, or none for the whole form. They are only the ones of the copies: the smear keeps its own
     * @param copied the same with all the bones that hang from them: a Smear takes a limb whole, and a Trail only the bones it is told
     * @param scaled the ones that hang from no other of them: one inside of another would change its size twice
     */
    public record Choice(Set<String> limbs, Set<String> copied, Set<String> scaled, int copies, float separation, Set<Value> values)
    {}

    /** Something a rule writes. */
    private record Target(Modifier modifier, String param, RuleShape shape)
    {
        private boolean isOf(VariableRule rule)
        {
            return rule.targetModifier.get().equals(this.modifier.instanceId.get()) && rule.targetParam.get().equals(this.param);
        }
    }

    private final SmearModifier smear;
    private final List<Modifier> host;
    private final ModifierKeyframeMaps maps;
    private final RuleVariables variables;
    private final TrailModifier trail;

    /** @return the Trail that makes the copies of a smear, or {@code null} */
    public static TrailModifier trailOf(SmearModifier smear, List<Modifier> host)
    {
        for (RuleLink link : links(smear, null, host, null))
        {
            for (Modifier modifier : host)
            {
                if (modifier instanceof TrailModifier trail && links(smear, trail, host, null).stream().anyMatch((other) -> other.variable() == link.variable() && isAt(other, trail)))
                {
                    return trail;
                }
            }
        }

        if (smear.getParent() instanceof ModifierStack stack)
        {
            int above = stack.getAllTyped().indexOf(smear) - 1;

            return above >= 0 && stack.getAllTyped().get(above) instanceof TrailModifier trail ? trail : null;
        }

        return null;
    }

    private static boolean isAt(RuleLink link, Modifier modifier)
    {
        return link.rule().targetModifier.get().equals(modifier.instanceId.get());
    }

    /**
     * The rules a smear and its Trail have as this makes them.
     *
     * @param value which ones, or {@code null} for all of them
     */
    private static List<RuleLink> links(SmearModifier smear, TrailModifier trail, List<Modifier> host, Value value)
    {
        List<RuleLink> links = new ArrayList<>();

        for (Modifier modifier : host)
        {
            if (modifier instanceof VariablesModifier owner)
            {
                for (VariableRule rule : owner.rules.getAllTyped())
                {
                    Value of = valueOf(smear, trail, rule);
                    RuleLink link = of == null || value != null && of != value ? null : RuleLink.read(owner, rule, shapeOf(rule, of));

                    if (link != null)
                    {
                        links.add(link);
                    }
                }
            }
        }

        return links;
    }

    /** @return what a rule would animate by its target, or {@code null} when it is not one of these */
    private static Value valueOf(SmearModifier smear, TrailModifier trail, VariableRule rule)
    {
        String param = rule.targetParam.get();

        if (rule.targetModifier.get().equals(smear.instanceId.get()))
        {
            return param.equals("envelope") ? Value.STRENGTH : param.equals("window") ? Value.SEPARATION : null;
        }

        if (trail == null || !rule.targetModifier.get().equals(trail.instanceId.get()))
        {
            return null;
        }

        return switch (param)
        {
            case "envelope" -> Value.STRENGTH;
            case "delay" -> Value.SEPARATION;
            case "min_opacity" -> Value.OPACITY;
            default -> isScale(param) ? Value.SCALE : null;
        };
    }

    private static boolean isScale(String param)
    {
        TrailLimbVariable.Parsed parsed = TrailLimbVariable.parse(param);

        return parsed == null ? param.startsWith(WHOLE_SCALE) : parsed.kindIndex() == SCALE_KIND;
    }

    private static RuleShape shapeOf(VariableRule rule, Value value)
    {
        return value == Value.SCALE ? SCALE : rule.targetParam.get().equals("delay") ? DELAY : RuleShape.VALUE;
    }

    /**
     * @param smear one that has copies ({@link #trailOf})
     * @param host  every modifier that runs with it
     * @param maps  the keys of the host, or {@code null} without them
     */
    public SmearCopies(SmearModifier smear, List<Modifier> host, ModifierKeyframeMaps maps)
    {
        this.smear = smear;
        this.host = host;
        this.maps = maps;
        this.variables = new RuleVariables(host, maps);
        this.trail = trailOf(smear, host);
    }

    /** @return the limbs that leave copies; none for the whole form */
    public Set<String> limbs()
    {
        return this.trail.targetFilter.getScope() == ModifierScope.LIMB ? new ModifierLimbChoice(this.trail, this.maps).limbs() : new HashSet<>();
    }

    public int copies()
    {
        return this.trail.copies.get();
    }

    public float separation()
    {
        return this.trail.delay.get();
    }

    /** Whether the separation has keys, so the number of the menu would do nothing. */
    public boolean isSeparationKeyed()
    {
        return links(this.smear, this.trail, this.host, Value.SEPARATION).stream().anyMatch(this.variables::isKeyed);
    }

    /** @return what is animated */
    public Set<Value> values()
    {
        Set<Value> values = new HashSet<>();

        for (Value value : Value.values())
        {
            if (links(this.smear, this.trail, this.host, value).stream().anyMatch((link) -> isAt(link, this.trail)))
            {
                values.add(value);
            }
        }

        return values;
    }

    /** @return the names of the variables with keys that would be lost */
    public List<String> losses(Set<Value> values)
    {
        return this.variables.losses(this.leaving(values));
    }

    private List<RuleLink> leaving(Set<Value> values)
    {
        List<RuleLink> leaving = new ArrayList<>();

        for (Value value : Value.values())
        {
            if (!values.contains(value))
            {
                leaving.addAll(links(this.smear, this.trail, this.host, value));
            }
        }

        return leaving;
    }

    /** @return the Variables modifier the values are in, or {@code null} when there are none */
    public VariablesModifier apply(Choice choice)
    {
        ModifierStack stack = this.smear.getParent() instanceof ModifierStack parent ? parent : null;

        if (stack == null)
        {
            throw new IllegalStateException("the smear has to be in a stack");
        }

        /* The whole stack is one change, so one undo takes all of it back */
        stack.preNotify(IValueListener.FLAG_UNMERGEABLE);

        try
        {
            this.scope(choice.limbs(), choice.copied());
            this.trail.copies.set(choice.copies());

            List<RuleLink> leaving = this.leaving(choice.values());

            /* Before the separation is written: it may have been only their keys that moved it */
            this.variables.remove(leaving);

            if (!this.isSeparationKeyed())
            {
                this.trail.delay.set(choice.separation());
                this.smear.window.set(choice.separation());
                links(this.smear, this.trail, this.host, Value.SEPARATION).forEach((link) -> link.variable().value.set(choice.separation()));
            }

            VariablesModifier owner = this.link(stack, choice);

            for (RuleLink link : leaving)
            {
                owner = this.variables.clear(link.owner()) && link.owner() == owner ? null : owner;
            }

            return owner;
        }
        finally
        {
            stack.postNotify(IValueListener.FLAG_UNMERGEABLE);
        }
    }

    /** In the same folder, and in the same place among the modifiers of the form. */
    private void goAlong(Modifier modifier)
    {
        modifier.group.set(this.smear.group.get());
        modifier.runsBefore.set(this.smear.runsBefore.get());
        modifier.runsAfter.set(this.smear.runsAfter.get());
    }

    private void scope(Set<String> limbs, Set<String> copied)
    {
        if (limbs.isEmpty())
        {
            this.trail.targetFilter.scope.set(ModifierScope.FORM.id);

            return;
        }

        new ModifierLimbChoice(this.trail, this.maps).choose(copied);
    }

    private VariablesModifier link(ModifierStack stack, Choice choice)
    {
        List<LimbRule> byLimb = LimbRule.of(this.smear, this.host);
        VariablesModifier owner = byLimb.isEmpty() ? null : byLimb.get(0).owner();
        VariablesModifier made = null;

        for (Value value : Value.values())
        {
            List<RuleLink> links = links(this.smear, this.trail, this.host, value);

            owner = links.isEmpty() ? owner : links.get(0).owner();
        }

        for (Value value : Value.values())
        {
            if (!choice.values().contains(value))
            {
                continue;
            }

            List<Target> targets = this.targets(value, choice.scaled());
            List<RuleLink> links = new ArrayList<>(links(this.smear, this.trail, this.host, value));
            List<RuleLink> old = links.stream().filter((link) -> targets.stream().noneMatch((target) -> target.isOf(link.rule()))).toList();
            VariablesModifier holder = links.isEmpty() ? owner : links.get(0).owner();
            DeclaredVariable variable = links.isEmpty() ? null : links.get(0).variable();

            for (Target target : targets)
            {
                if (this.isTaken(target))
                {
                    continue;
                }

                if (holder == null)
                {
                    holder = owner = made = this.variables.make();
                    this.goAlong(made);
                }

                variable = variable == null ? this.declare(holder, value) : variable;
                holder.rules.addRule(RuleLink.create(target.modifier().instanceId.get(), target.param(), target.shape(), variable));
            }

            /* After the new ones are there, or its variable would go with its keys */
            this.variables.remove(old);
        }

        if (made != null)
        {
            stack.addModifier(stack.getAllTyped().indexOf(this.smear) + 1, made);
        }

        return owner;
    }

    /** Whether some rule writes it already: one of these, or one of the author. */
    private boolean isTaken(Target target)
    {
        for (Modifier modifier : this.host)
        {
            if (modifier instanceof VariablesModifier owner && owner.rules.getAllTyped().stream().anyMatch(target::isOf))
            {
                return true;
            }
        }

        return false;
    }

    private List<Target> targets(Value value, Collection<String> scaled)
    {
        return switch (value)
        {
            case STRENGTH -> List.of(new Target(this.smear, "envelope", RuleShape.VALUE), new Target(this.trail, "envelope", RuleShape.VALUE));
            case SEPARATION -> List.of(new Target(this.trail, "delay", DELAY), new Target(this.smear, "window", RuleShape.VALUE));
            case OPACITY -> List.of(new Target(this.trail, "min_opacity", RuleShape.VALUE));
            case SCALE -> this.scales(scaled);
        };
    }

    private List<Target> scales(Collection<String> scaled)
    {
        List<Target> targets = new ArrayList<>();
        boolean whole = scaled.isEmpty() || scaled.contains(LimbTarget.SELF_SEGMENT);

        for (int axis = 0; axis < TrailLimbVariable.AXES.size(); axis++)
        {
            if (whole)
            {
                targets.add(new Target(this.trail, WHOLE_SCALE + TrailLimbVariable.AXES.get(axis), SCALE));

                continue;
            }

            /* Around its joint: the size of the whole copy is around the origin of the form, and a limb would come off it */
            for (String limb : scaled)
            {
                LimbTarget target = LimbTarget.parse(limb);

                if (target != null)
                {
                    targets.add(new Target(this.trail, TrailLimbVariable.id(target.getChain(), target.isSelf() ? LimbVariableId.SELF : target.getBone(), SCALE_KIND, axis), SCALE));
                }
            }
        }

        return targets;
    }

    /** It starts as things are, with their keys too, so nothing changes until it does. */
    private DeclaredVariable declare(VariablesModifier owner, Value value)
    {
        return switch (value)
        {
            case STRENGTH -> this.variables.declare(owner, value.variable, this.smear.envelope.get(), ModifierKeyframePaths.path(this.smear.instanceId.get(), "envelope"));
            case SEPARATION -> this.variables.declare(owner, value.variable, this.trail.delay.get(), ModifierKeyframePaths.path(this.smear.instanceId.get(), "window"));
            case OPACITY -> this.variables.declare(owner, value.variable, this.trail.minOpacity.get(), ModifierKeyframePaths.path(this.trail.instanceId.get(), "min_opacity"));
            case SCALE -> this.variables.declare(owner, value.variable, 1F, null);
        };
    }
}
