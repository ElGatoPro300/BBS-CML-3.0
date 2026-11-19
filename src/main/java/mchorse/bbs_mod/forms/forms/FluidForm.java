package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.forms.forms.utils.fluid.FluidParameters;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

/** Serializable fluid form. All adjustable fields participate in native copy and animation. */
public class FluidForm extends Form
{
    public final ValueInt mode = new ValueInt("mode", 0, 0, 2);
    public final ValueInt quality = new ValueInt("quality", 1, 0, 2);
    public final ValueInt seed = new ValueInt("seed", 0);
    public final ValueFloat width = new ValueFloat("width", 10F, 0.05F, 1024F);
    public final ValueFloat depth = new ValueFloat("depth", 10F, 0.05F, 1024F);
    public final ValueFloat radius = new ValueFloat("radius", 1F, 0.025F, 64F);
    public final ValueFloat amplitude = new ValueFloat("amplitude", 0.25F, 0F, 8F);
    public final ValueFloat frequency = new ValueFloat("frequency", 1F, 0.01F, 16F);
    public final ValueFloat flowSpeed = new ValueFloat("flow_speed", 1F, 0F, 8F);
    public final ValueFloat turbulence = new ValueFloat("turbulence", 0.1F, 0F, 1F);
    public final ValueFloat damping = new ValueFloat("damping", 0.5F, 0F, 1F);
    public final ValueFloat tension = new ValueFloat("tension", 0.5F, 0F, 1F);
    public final ValueFloat sensitivity = new ValueFloat("sensitivity", 0.5F, 0F, 2F);
    public final ValueBoolean interactions = new ValueBoolean("interactions", true);
    public final ValueColor color = new ValueColor("color", new Color(0.1F, 0.55F, 0.9F, 0.75F));
    public final ValueLink texture = new ValueLink("texture", Link.assets("textures/fluid.png"));

    public FluidForm()
    {
        for (BaseValue value : new BaseValue[] {
            this.mode, this.quality, this.seed, this.width, this.depth, this.radius,
            this.amplitude, this.frequency, this.flowSpeed, this.turbulence, this.damping,
            this.tension, this.sensitivity, this.interactions, this.color, this.texture
        })
        {
            this.add(value);
        }
    }

    public FluidParameters parameters()
    {
        return new FluidParameters(
            this.mode.get(),
            this.quality.get(),
            this.width.get(),
            this.depth.get(),
            this.radius.get(),
            this.amplitude.get(),
            this.frequency.get(),
            this.flowSpeed.get(),
            this.turbulence.get(),
            this.damping.get(),
            this.tension.get(),
            this.seed.get()
        );
    }
}
