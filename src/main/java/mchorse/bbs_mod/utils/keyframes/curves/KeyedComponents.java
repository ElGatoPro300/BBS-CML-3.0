package mchorse.bbs_mod.utils.keyframes.curves;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Which components of its value a keyframe holds. A keyframe holds all of them unless told otherwise; the ones it does not
 * hold pass through it, from the previous keyframe that holds them to the next one.
 */
public final class KeyedComponents
{
    /** Whether the listed components are the only ones held, instead of the only ones not held. */
    private boolean partial;
    /** Bones without any component listed are not in it. */
    private final Map<String, EnumSet<TransformCurveComponent>> listed = new TreeMap<>();

    public boolean isAll()
    {
        return !this.partial && this.listed.isEmpty();
    }

    /** Whether nothing is held, so the keyframe does nothing. */
    public boolean isNone()
    {
        return this.partial && this.listed.isEmpty();
    }

    public boolean has(String bone, TransformCurveComponent component)
    {
        if (this.isAll())
        {
            return true;
        }

        Set<TransformCurveComponent> components = this.listed.get(bone);

        return (components != null && components.contains(component)) == this.partial;
    }

    /** Whether the component is the only one held. */
    public boolean isOnly(String bone, TransformCurveComponent component)
    {
        return this.partial && this.listed.size() == 1 && this.listed.containsKey(bone) && this.listed.get(bone).size() == 1 && this.has(bone, component);
    }

    public void set(String bone, TransformCurveComponent component, boolean keyed)
    {
        if (keyed == this.partial)
        {
            this.listed.computeIfAbsent(bone, (key) -> EnumSet.noneOf(TransformCurveComponent.class)).add(component);
        }
        else if (this.listed.containsKey(bone))
        {
            this.listed.get(bone).remove(component);

            if (this.listed.get(bone).isEmpty()) this.listed.remove(bone);
        }
    }

    public void setOnly(String bone, TransformCurveComponent component)
    {
        this.partial = true;
        this.listed.clear();
        this.set(bone, component, true);
    }

    public void setAll()
    {
        this.partial = false;
        this.listed.clear();
    }

    /** The bones of the components that are listed one by one. */
    Set<String> bones()
    {
        return new HashSet<>(this.listed.keySet());
    }

    public void copy(KeyedComponents components)
    {
        if (components == this)
        {
            return;
        }

        this.partial = components.partial;
        this.listed.clear();
        components.listed.forEach((bone, list) -> this.listed.put(bone, EnumSet.copyOf(list)));
    }

    public BaseType toData()
    {
        MapType data = new MapType();
        MapType bones = new MapType();

        this.listed.forEach((bone, components) ->
        {
            ListType list = new ListType();

            components.forEach((component) -> list.addString(component.name()));
            bones.put(bone, list);
        });

        data.putBool("partial", this.partial);
        data.put("components", bones);

        return data;
    }

    public void fromData(BaseType data)
    {
        this.setAll();

        if (data == null || !data.isMap())
        {
            return;
        }

        this.partial = data.asMap().getBool("partial");

        for (Map.Entry<String, BaseType> entry : data.asMap().getMap("components"))
        {
            if (!entry.getValue().isList())
            {
                continue;
            }

            ListType list = entry.getValue().asList();

            for (int i = 0; i < list.size(); i++)
            {
                String name = list.getString(i);

                for (TransformCurveComponent component : TransformCurveComponent.ALL)
                {
                    if (component.name().equals(name)) this.set(entry.getKey(), component, this.partial);
                }
            }
        }
    }

    @Override
    public boolean equals(Object obj)
    {
        return obj instanceof KeyedComponents components && this.partial == components.partial && this.listed.equals(components.listed);
    }

    @Override
    public int hashCode()
    {
        return 31 * this.listed.hashCode() + Boolean.hashCode(this.partial);
    }
}
