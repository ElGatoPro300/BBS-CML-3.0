package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.lighting.DynamicLightSource;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/** A form that only emits light: the model block holding it, or the entity wearing it, glows at the level. */
public class LightForm extends Form
{
    public final ValueBoolean enabled = new ValueBoolean("enabled", true);
    public final ValueInt level = new ValueInt("level", 15, 0, 15);
    public final ValueFloat radius = new ValueFloat("radius", 0F, 0F, DynamicLightSource.MAX_RADIUS);

    public LightForm()
    {
        super();

        this.add(this.enabled);
        this.add(this.level);
        this.add(this.radius);
    }

    /** The light the form emits, 0 when it is off. */
    public int getEmittedLevel()
    {
        return this.enabled.get() ? Math.max(0, Math.min(15, this.level.get())) : 0;
    }

    /** Effective dynamic light radius in blocks (0 in the value means automatic from light level). */
    public float getEffectiveRadius()
    {
        return DynamicLightSource.computeEffectiveRadius(this.getEmittedLevel(), this.radius.get());
    }
}
