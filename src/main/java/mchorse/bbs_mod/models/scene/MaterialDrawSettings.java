package mchorse.bbs_mod.models.scene;

import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormMaterial;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.modifiers.material.MaterialTable;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.resources.LinkUtils;

import java.util.HashMap;
import java.util.Map;

/** Immutable snapshot: deferred draws must never observe a later actor's runtime material values. */
public record MaterialDrawSettings(Map<String, Entry> materials, float normal, float specular, Link baseTexture, MaterialTable table, int tableOwner)
{
    public record Entry(Link texture, float normal, float specular)
    {
        public Entry
        {
            texture = LinkUtils.copy(texture);
        }
    }

    public MaterialDrawSettings
    {
        materials = Map.copyOf(materials);
        baseTexture = LinkUtils.copy(baseTexture);
    }

    public MaterialDrawSettings(Map<String, Entry> materials, float normal, float specular)
    {
        this(materials, normal, specular, null, null, 0);
    }

    public static MaterialDrawSettings defaults()
    {
        return new MaterialDrawSettings(Map.of(), 1F, 1F, null, null, 0);
    }

    public MaterialDrawSettings withTable(Link baseTexture, MaterialTable table, int tableOwner)
    {
        return new MaterialDrawSettings(this.materials, this.normal, this.specular, baseTexture, table, tableOwner);
    }

    public static MaterialDrawSettings capture(ModelForm form)
    {
        Map<String, Entry> entries = new HashMap<>();
        for (BaseValue value : form.materials.getAll())
        {
            if (value instanceof FormMaterial material)
            {
                entries.put(ValueMaterials.name(material.getId()), new Entry(material.texture.get(),
                    material.normal(form.pbrNormalIntensity.get()), material.specular(form.pbrSpecularIntensity.get())));
            }
        }
        return new MaterialDrawSettings(entries, form.pbrNormalIntensity.get(), form.pbrSpecularIntensity.get());
    }

    public Entry get(String name)
    {
        return this.materials.getOrDefault(name, new Entry(null, this.normal, this.specular));
    }
}
