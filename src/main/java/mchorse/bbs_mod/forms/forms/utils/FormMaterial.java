package mchorse.bbs_mod.forms.forms.utils;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** One form's authored material choices; runtime keyframes use the ordinary Value mechanism. */
public final class FormMaterial extends ValueGroup
{
    public final ValueLink texture = new ValueLink("texture", null);
    public final ValueFloat normal = new ValueFloat("pbr_normal_intensity", 1F, 0F, 4F);
    public final ValueFloat specular = new ValueFloat("pbr_specular_intensity", 1F, 0F, 4F);
    public final ValueBoolean inheritNormal = new ValueBoolean("inherit_normal", true);
    public final ValueBoolean inheritSpecular = new ValueBoolean("inherit_specular", true);

    public FormMaterial(String id)
    {
        super(id);
        this.add(this.texture);
        this.add(this.normal);
        this.add(this.specular);
        this.inheritNormal.invisible();
        this.inheritSpecular.invisible();
        this.add(this.inheritNormal);
        this.add(this.inheritSpecular);
    }

    public float normal(float fallback)
    {
        return !this.inheritNormal.get() || !this.normal.isDefault() || this.normal.getRuntimeValue() != null ? this.normal.get() : fallback;
    }

    @Override
    public void reset()
    {
        this.preNotify();
        this.defaults();
        this.postNotify();
    }

    @Override
    public void fromData(BaseType data)
    {
        this.defaults();
        super.fromData(data);
    }

    private void defaults()
    {
        this.texture.setDirect(null);
        this.normal.setDirect(1F);
        this.specular.setDirect(1F);
        this.inheritNormal.setDirect(true);
        this.inheritSpecular.setDirect(true);
    }

    public float specular(float fallback)
    {
        return !this.inheritSpecular.get() || !this.specular.isDefault() || this.specular.getRuntimeValue() != null ? this.specular.get() : fallback;
    }
}
