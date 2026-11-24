package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.ChickenEntityModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Discovers each renderer's baked hierarchy without serializing reflected field names. */
public final class MobSkeleton
{
    private final Map<String, ModelPart> parts = new TreeMap<>();
    private final Map<String, String> drivers = new TreeMap<>();

    public MobSkeleton(EntityModel<?> model)
    {
        Set<ModelPart> roots = Collections.newSetFromMap(new IdentityHashMap<>());

        for (Class<?> type = model.getClass(); type != Object.class; type = type.getSuperclass())
        {
            for (Field field : type.getDeclaredFields())
            {
                if (field.getType() != ModelPart.class)
                {
                    continue;
                }

                try
                {
                    field.setAccessible(true);
                    ModelPart part = (ModelPart) field.get(model);

                    if (part == null)
                    {
                        continue;
                    }

                    while (((MobModelPart) (Object) part).bbs$getParent() != null)
                    {
                        part = ((MobModelPart) (Object) part).bbs$getParent();
                    }

                    roots.add(part);
                }
                catch (IllegalAccessException exception)
                {
                    throw new IllegalStateException(exception);
                }
            }
        }

        for (ModelPart root : roots)
        {
            if (model instanceof SinglePartEntityModel)
            {
                this.add(root, "root");
            }
            else
            {
                for (Map.Entry<String, ModelPart> child : ((MobModelPart) (Object) root).bbs$getChildren().entrySet())
                {
                    this.add(child.getValue(), child.getKey());
                }
            }
        }
        /* Vanilla renders these head accessories as siblings, not children. */
        if (model instanceof BipedEntityModel)
        {
            this.drivers.put("hat", "head");
        }
        else if (model instanceof ChickenEntityModel)
        {
            this.drivers.put("beak", "head");
            this.drivers.put("red_thing", "head");
        }
    }

    public ModelPart getDriver(String bone)
    {
        String driver = this.drivers.get(bone);

        return driver == null ? null : this.parts.get(driver);
    }

    private void add(ModelPart part, String name)
    {
        this.parts.putIfAbsent(name, part);

        for (Map.Entry<String, ModelPart> child : ((MobModelPart) (Object) part).bbs$getChildren().entrySet())
        {
            this.add(child.getValue(), name.equals("root") ? child.getKey() : name + "." + child.getKey());
        }
    }

    public Map<String, ModelPart> getParts()
    {
        return Collections.unmodifiableMap(this.parts);
    }

    /** @return the name of the bone this part is, or {@code null} when it is none of this model's */
    public String nameOf(ModelPart part)
    {
        for (Map.Entry<String, ModelPart> entry : this.parts.entrySet())
        {
            if (entry.getValue() == part)
            {
                return entry.getKey();
            }
        }

        return null;
    }
}
