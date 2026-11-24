package mchorse.bbs_mod.camera.clips.modifiers;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValueExpression;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.variables.FilmVariablesLookup;
import mchorse.bbs_mod.film.variables.HostVariables;
import mchorse.bbs_mod.film.variables.TimelineMathBuilder;
import mchorse.bbs_mod.film.variables.VariableReferences;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.math.IExpression;
import mchorse.bbs_mod.math.Variable;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Math modifier
 * 
 * Probably the most complex modifier in Aperture. This modifier accepts 
 * a math expression (which supports basic operators, variables and 
 * functions) written by user, and calculates the value based on that 
 * expression.
 * 
 * This modifier provides all essential input variables for math 
 * expressions, such as: position, angle, progress, progress offset from 
 * fixture, current value and more!
 *
 * It also reads the <b>global</b> variables of the film timeline ({@code bbs.global.<id>}), sampled at the tick of the clip
 * context. A camera clip has no host replay, so no local track can answer {@code bbs.local.<id>}: that name reads 0 (the formula
 * still parses) and, like a global that does not exist, it is noted in {@link #getVariableIssues()}.
 */
public class MathClip extends ComponentClip
{
    public TimelineMathBuilder builder = new TimelineMathBuilder();

    /** The global variables of the film this clip belongs to; none when the clip is not in a film. */
    private final HostVariables variables = new HostVariables(() -> null, this::filmGlobals);
    /** The timeline variables the expression named that could not be read, since the issues were last cleared. */
    private final Set<String> variableIssues = new LinkedHashSet<>();

    public Variable varTicks;
    public Variable varOffset;
    public Variable varTransition;
    public Variable varDuration;
    public Variable varProgress;
    public Variable varFactor;
    public Variable varVelocity;
    public Variable varDistance;

    public Variable varValue;

    public Variable varX;
    public Variable varY;
    public Variable varZ;

    public Variable varYaw;
    public Variable varPitch;
    public Variable varRoll;
    public Variable varFov;

    public final ValueExpression expression = new ValueExpression("expression", this.builder);

    public MathClip()
    {
        super();

        this.add(this.expression);

        this.varTicks = this.builder.register("t");
        this.varOffset = this.builder.register("o");
        this.varTransition = this.builder.register("pt");
        this.varDuration = this.builder.register("d");
        this.varProgress = this.builder.register("p");
        this.varFactor = this.builder.register("f");
        this.varVelocity = this.builder.register("v");
        this.varDistance = this.builder.register("dt");

        this.varValue = this.builder.register("value");

        this.varX = this.builder.register("x");
        this.varY = this.builder.register("y");
        this.varZ = this.builder.register("z");

        this.varYaw = this.builder.register("yaw");
        this.varPitch = this.builder.register("pitch");
        this.varRoll = this.builder.register("roll");
        this.varFov = this.builder.register("fov");
    }

    /** The names of timeline variables the expression asked for that could not be read (a missing track, a local, no film). */
    public Set<String> getVariableIssues()
    {
        return Set.copyOf(this.variableIssues);
    }

    /**
     * The timeline variables a text names that this clip cannot read: a global that does not exist, any local (a camera clip has
     * no host replay) and every global when the clip is in no film. For the red mark of the editor.
     */
    public List<String> unknownVariables(String text)
    {
        FilmVariablesLookup lookup = this.variables.lookup(0D);

        return VariableReferences.unknown(text, lookup::has);
    }

    public void clearVariableIssues()
    {
        this.variableIssues.clear();
    }

    private VariableTracks filmGlobals()
    {
        Object node = this.getParent();

        while (node instanceof BaseValue value)
        {
            if (value instanceof Film film)
            {
                return film.globalVariables;
            }

            node = value.getParent();
        }

        return null;
    }

    @Override
    public void applyClip(ClipContext context, Position position)
    {
        IExpression expression = this.expression.get();

        if (expression != null)
        {
            int duration = this.duration.get();

            this.varVelocity.set(context.velocity);
            this.varDistance.set(context.distance);

            this.varTicks.set(context.ticks);
            this.varOffset.set(context.relativeTick);
            this.varTransition.set(context.transition);
            this.varDuration.set(duration);
            this.varProgress.set(context.relativeTick + context.transition);
            this.varFactor.set((double) (context.relativeTick + context.transition) / duration);

            this.varX.set(position.point.x);
            this.varY.set(position.point.y);
            this.varZ.set(position.point.z);

            this.varYaw.set(position.angle.yaw);
            this.varPitch.set(position.angle.pitch);
            this.varRoll.set(position.angle.roll);
            this.varFov.set(position.angle.fov);

            if (!this.builder.getTimelineVariables().isEmpty())
            {
                FilmVariablesLookup lookup = this.variables.lookup(context.ticks + context.transition);

                this.builder.load(lookup);

                /* The builder keeps the names of earlier versions of the expression: only the ones it uses now are a problem */
                if (!lookup.missing().isEmpty())
                {
                    String text = this.expression.toString();

                    for (String name : lookup.missing())
                    {
                        if (text.contains(name))
                        {
                            this.variableIssues.add(name);
                        }
                    }
                }
            }

            if (this.isActive(0))
            {
                this.varValue.set(position.point.x);
                position.point.x = expression.get().doubleValue();
            }

            if (this.isActive(1))
            {
                this.varValue.set(position.point.y);
                position.point.y = expression.get().doubleValue();
            }

            if (this.isActive(2))
            {
                this.varValue.set(position.point.z);
                position.point.z = expression.get().doubleValue();
            }

            if (this.isActive(3))
            {
                this.varValue.set(position.angle.yaw);
                position.angle.yaw = (float) expression.get().doubleValue();
            }

            if (this.isActive(4))
            {
                this.varValue.set(position.angle.pitch);
                position.angle.pitch = (float) expression.get().doubleValue();
            }

            if (this.isActive(5))
            {
                this.varValue.set(position.angle.roll);
                position.angle.roll = (float) expression.get().doubleValue();
            }

            if (this.isActive(6))
            {
                this.varValue.set(position.angle.fov);
                position.angle.fov = (float) expression.get().doubleValue();
            }
        }
    }

    @Override
    public Clip create()
    {
        return new MathClip();
    }
}
