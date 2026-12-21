package mchorse.bbs_mod.forms.forms.utils;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueGroup;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/** Material names are encoded as path-safe keys, including names containing slashes or colons. */
public final class ValueMaterials extends ValueGroup implements IDynamicTrackContainer
{
    public ValueMaterials(String id)
    {
        super(id);
    }

    public static String key(String name)
    {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(name.getBytes(StandardCharsets.UTF_8));
    }

    public static String name(String key)
    {
        return new String(Base64.getUrlDecoder().decode(key), StandardCharsets.UTF_8);
    }

    public FormMaterial material(String name)
    {
        return this.get(key(name)) instanceof FormMaterial material ? material : null;
    }

    public BaseValueBasic<?> legacyProperty(String path)
    {
        FormMaterial exact = this.material(path);
        if (exact != null) return exact.texture;
        for (String suffix : List.of(":pbr_normal_intensity", ":pbr_specular_intensity"))
        {
            if (!path.endsWith(suffix)) continue;
            FormMaterial material = this.material(path.substring(0, path.length() - suffix.length()));
            if (material != null) return (BaseValueBasic<?>) material.get(suffix.substring(1));
        }
        return null;
    }

    /** Merely discovering a material does not create an undo step or alter its persistent defaults. */
    public FormMaterial ensure(String name)
    {
        String key = key(name);
        if (this.get(key) instanceof FormMaterial material) return material;
        FormMaterial material = new FormMaterial(key);
        this.add(material);
        return material;
    }

    @Override
    public List<String> getTrackPaths()
    {
        List<String> paths = new ArrayList<>();

        for (BaseValue entry : this.getAll())
        {
            for (BaseValue channel : ((FormMaterial) entry).getAll())
            {
                if (channel.isVisible())
                {
                    paths.add(entry.getId() + "/" + channel.getId());
                }
            }
        }

        return paths;
    }

    @Override
    public BaseValueBasic<?> findTrack(String entry, String channel)
    {
        try
        {
            return (BaseValueBasic<?>) this.ensure(name(entry)).get(channel);
        }
        catch (IllegalArgumentException exception)
        {
            return null;
        }
    }

    @Override
    public void fromData(BaseType data)
    {
        this.removeAll();
        if (!data.isMap()) return;
        for (Map.Entry<String, BaseType> entry : data.asMap())
        {
            FormMaterial material = new FormMaterial(entry.getKey());
            this.add(material);
            material.fromData(entry.getValue());
        }
    }

    @Override
    protected boolean canPersist(BaseValue value)
    {
        return !value.isDefault();
    }

    @Override
    public void copy(BaseValueGroup group)
    {
        if (group instanceof ValueMaterials materials) this.fromData(materials.toData());
        else super.copy(group);
    }
}
