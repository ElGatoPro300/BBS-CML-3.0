package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/** A form that only emits light: the model block holding it, or the entity wearing it, glows at the level. */
public class LightForm extends Form
{
    public final ValueBoolean enabled = new ValueBoolean("enabled", true);
    public final ValueInt level = new ValueInt("level", 15, 0, 15);

    public LightForm()
    {
        super();

        this.add(this.enabled);
        this.add(this.level);
    }

    /** The light the form emits, 0 when it is off. */
    public int getEmittedLevel()
    {
        return this.enabled.get() ? Math.max(0, Math.min(15, this.level.get())) : 0;
    }
}
