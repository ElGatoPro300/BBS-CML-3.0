package mchorse.bbs_mod.modifiers.smear;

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
 * A smear that also leaves copies: a Trail right above a Smear Frames, and the variables that move both. It reads back what it made, so it can be changed later, and
 * leaves the rules of the author alone. Nothing says that they belong together but their rules and their place. Zero-UI.
 */
public final class SmearCopies
{
    public static final int COPIES = 3;
    public static final float SEPARATION = 1F;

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
     * @param limbs  the target ids of the limbs, or none for the whole form. A smear that is there keeps its own: they are only the ones of the copies
     * @param copied the ones of the form with everything that hangs from them: a Smear takes a limb whole, and a Trail only the bones it is told
     * @param scaled the ones of the form that hang from no other of them: one inside of another would change its size twice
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
    /** {@code null} when there are no copies yet. */
    private final TrailModifier trail;
    /** Whether the smear is made together with its copies, and was not there before. */
    private final boolean fresh;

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
     * @param smear it does not have to be in a stack yet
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
        this.fresh = smear.getParent() == null;
    }

    /** @return the limbs that leave copies, or the ones that smear when there are no copies yet; none for the whole form */
    public Set<String> limbs()
    {
        Modifier from = this.trail == null ? this.smear : this.trail;
        Set<String> limbs = from.targetFilter.getScope() == ModifierScope.LIMB ? new ModifierLimbChoice(from, this.maps).limbs() : new HashSet<>();

        limbs.removeIf((limb) -> !isOwn(limb));

        return limbs;
    }

    public int copies()
    {
        return this.trail == null ? COPIES : this.trail.copies.get();
    }

    /** One that is there goes on as it was: the copies start as far apart as it looks back. */
    public float separation()
    {
        return this.trail != null ? this.trail.delay.get() : this.fresh ? SEPARATION : this.smear.window.get();
    }

    /** Whether the separation has keys, so the number of the menu would do nothing. */
    public boolean isSeparationKeyed()
    {
        return links(this.smear, this.trail, this.host, Value.SEPARATION).stream().anyMatch(this.variables::isKeyed)
            || this.trail == null && this.maps != null && this.maps.decides(ModifierKeyframePaths.path(this.smear.instanceId.get(), "window"));
    }

    /** @return what is animated, or what it is good to animate when there are no copies yet */
    public Set<Value> values()
    {
        Set<Value> values = new HashSet<>();

        if (this.trail == null)
        {
            values.add(Value.STRENGTH);

            /* Its keys go on moving both */
            if (this.isSeparationKeyed())
            {
                values.add(Value.SEPARATION);
            }

            return values;
        }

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
            TrailModifier trail = this.trail == null ? this.addTrail(stack) : this.trail;

            this.scope(trail, choice.limbs(), choice.copied());
            trail.copies.set(choice.copies());

            List<RuleLink> leaving = this.leaving(choice.values());

            /* Before the separation is written: it may have been only their keys that moved it */
            this.variables.remove(leaving);

            boolean keyed = this.isSeparationKeyed();

            if (!keyed || this.trail == null)
            {
                trail.delay.set(choice.separation());
            }

            if (!keyed)
            {
                this.smear.window.set(choice.separation());
                links(this.smear, trail, this.host, Value.SEPARATION).forEach((link) -> link.variable().value.set(choice.separation()));
            }

            VariablesModifier owner = this.link(stack, trail, choice);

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

    /** Above the Smear, so it runs once for each copy, with the values there are now: a change of the strength reaches all of them at once. */
    private TrailModifier addTrail(ModifierStack stack)
    {
        TrailModifier trail = new TrailModifier();

        this.goAlong(trail);
        trail.limbTravel.set(true);
        trail.targetFilter.includeBodyParts.set(this.smear.targetFilter.includeBodyParts.get());
        stack.addModifier(stack.getAllTyped().indexOf(this.smear), trail);

        return trail;
    }

    /** In the same folder, and in the same place among the modifiers of the form. */
    private void goAlong(Modifier modifier)
    {
        modifier.group.set(this.smear.group.get());
        modifier.runsBefore.set(this.smear.runsBefore.get());
        modifier.runsAfter.set(this.smear.runsAfter.get());
    }

    private void scope(TrailModifier trail, Set<String> limbs, Set<String> copied)
    {
        if (limbs.isEmpty())
        {
            trail.targetFilter.scope.set(ModifierScope.FORM.id);

            return;
        }

        /* One that is there goes on with what it was on: a whole form that smears can leave copies of an arm */
        if (this.fresh)
        {
            new ModifierLimbChoice(this.smear, this.maps).choose(limbs);
        }

        new ModifierLimbChoice(trail, this.maps).choose(copied);
    }

    /** Whether a limb is a bone of the form, and not of a body part. */
    public static boolean isOwn(String limb)
    {
        LimbTarget target = LimbTarget.parse(limb);

        return target != null && !target.isSelf() && target.getChain().isEmpty();
    }

    private VariablesModifier link(ModifierStack stack, TrailModifier trail, Choice choice)
    {
        List<LimbRule> byLimb = LimbRule.of(this.smear, this.host);
        VariablesModifier owner = byLimb.isEmpty() ? null : byLimb.get(0).owner();
        VariablesModifier made = null;

        for (Value value : Value.values())
        {
            List<RuleLink> links = links(this.smear, trail, this.host, value);

            owner = links.isEmpty() ? owner : links.get(0).owner();
        }

        for (Value value : Value.values())
        {
            if (!choice.values().contains(value))
            {
                continue;
            }

            List<Target> targets = this.targets(trail, value, choice.scaled());
            List<RuleLink> links = new ArrayList<>(links(this.smear, trail, this.host, value));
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

                variable = variable == null ? this.declare(holder, trail, value) : variable;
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

    private List<Target> targets(TrailModifier trail, Value value, Collection<String> scaled)
    {
        return switch (value)
        {
            case STRENGTH -> List.of(new Target(this.smear, "envelope", RuleShape.VALUE), new Target(trail, "envelope", RuleShape.VALUE));
            case SEPARATION -> List.of(new Target(trail, "delay", DELAY), new Target(this.smear, "window", RuleShape.VALUE));
            case OPACITY -> List.of(new Target(trail, "min_opacity", RuleShape.VALUE));
            case SCALE -> this.scales(trail, scaled);
        };
    }

    private List<Target> scales(TrailModifier trail, Collection<String> scaled)
    {
        List<Target> targets = new ArrayList<>();

        for (int axis = 0; axis < TrailLimbVariable.AXES.size(); axis++)
        {
            if (scaled.isEmpty())
            {
                targets.add(new Target(trail, WHOLE_SCALE + TrailLimbVariable.AXES.get(axis), SCALE));
            }

            /* Around its joint: the size of the whole copy is around the origin of the form, and a limb would come off it */
            for (String limb : scaled)
            {
                targets.add(new Target(trail, TrailLimbVariable.id(LimbTarget.parse(limb).getBone(), SCALE_KIND, axis), SCALE));
            }
        }

        return targets;
    }

    /** It starts as things are, with their keys too, so nothing changes until it does. */
    private DeclaredVariable declare(VariablesModifier owner, TrailModifier trail, Value value)
    {
        return switch (value)
        {
            case STRENGTH -> this.variables.declare(owner, value.variable, this.smear.envelope.get(), ModifierKeyframePaths.path(this.smear.instanceId.get(), "envelope"));
            case SEPARATION -> this.variables.declare(owner, value.variable, trail.delay.get(), ModifierKeyframePaths.path(this.smear.instanceId.get(), "window"));
            case OPACITY -> this.variables.declare(owner, value.variable, trail.minOpacity.get(), ModifierKeyframePaths.path(trail.instanceId.get(), "min_opacity"));
            case SCALE -> this.variables.declare(owner, value.variable, 1F, null);
        };
    }
}
