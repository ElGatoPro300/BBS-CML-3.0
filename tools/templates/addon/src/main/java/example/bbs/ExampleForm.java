package example.bbs;

import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

public class ExampleForm extends ModelForm
{
    public final ValueFloat strength = new ValueFloat("bbs_example:strength", 1F);
    public final ValueFloat detail = new ValueFloat("bbs_example:strength_detail", 0F);

    public ExampleForm()
    {
        this.add(this.strength);
        this.add(this.detail);
        this.model.set("bbs_example:models/cube");
    }
}
