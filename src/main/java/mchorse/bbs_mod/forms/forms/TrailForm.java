package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

public class TrailForm extends Form
{
    public final ValueLink texture = new ValueLink("texture", Link.assets("textures/default_trail.png"));
    public final ValueFloat length = new ValueFloat("length", 10F);
    public final ValueBoolean loop = new ValueBoolean("loop", false);
    public final ValueBoolean paused = new ValueBoolean("paused", false);

    public final ValueColor startColor = new ValueColor("start_color", Color.white());
    public final ValueColor endColor = new ValueColor("end_color", Color.white());
    public final ValueFloat startWidth = new ValueFloat("start_width", 1F, 0F, 10F);
    public final ValueFloat endWidth = new ValueFloat("end_width", 1F, 0F, 10F);
    public final ValueInt smoothness = new ValueInt("smoothness", 0, 0, 8);
    public final ValueBoolean billboard = new ValueBoolean("billboard", false);
    public final ValueBoolean additive = new ValueBoolean("additive", false);

    public TrailForm()
    {
        this.add(this.texture);
        this.add(this.length);
        this.add(this.loop);
        this.add(this.paused);

        this.add(this.startColor);
        this.add(this.endColor);
        this.add(this.startWidth);
        this.add(this.endWidth);

        this.smoothness.invisible();
        this.add(this.smoothness);

        this.billboard.invisible();
        this.add(this.billboard);

        this.additive.invisible();
        this.add(this.additive);
    }
}
