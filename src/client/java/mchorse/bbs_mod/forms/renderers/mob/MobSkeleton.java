package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.CatEntityModel;
import net.minecraft.client.render.entity.model.ChickenEntityModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.QuadrupedEntityModel;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Discovers each renderer's baked hierarchy without serializing reflected field names. */
public final class MobSkeleton
{
    private final EntityModel<?> model;
    private final Map<String, ModelPart> parts = new TreeMap<>();
    private final Map<String, String> drivers = new TreeMap<>();

    public MobSkeleton(EntityModel<?> model)
    {
        this.model = model;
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
            if (!(model instanceof BipedEntityModel)
                && !(model instanceof QuadrupedEntityModel)
                && !(model instanceof ChickenEntityModel)
                && !(model instanceof CatEntityModel))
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
            this.addDriver("hat", "head");
        }
        else if (model instanceof ChickenEntityModel)
        {
            this.addDriver("beak", "head");
            this.addDriver("red_thing", "head");
        }
    }

    private void addDriver(String bone, String driver)
    {
        ModelPart part = this.parts.get(bone);
        ModelPart parent = this.parts.get(driver);

        if (part != null && parent != null && ((MobModelPart) (Object) part).bbs$getParent() != parent)
        {
            this.drivers.put(bone, driver);
        }
    }

    public ModelPart getDriver(String bone)
    {
        String driver = this.drivers.get(bone);

        return driver == null ? null : this.parts.get(driver);
    }

    public EntityModel<?> getModel()
    {
        return this.model;
    }

    private void add(ModelPart part, String name)
    {
        this.parts.putIfAbsent(name, part);

        for (Map.Entry<String, ModelPart> child : ((MobModelPart) (Object) part).bbs$getChildren().entrySet())
        {
            String childName = child.getKey();
            /* These former siblings became head children; keep their existing film channel names. */
            boolean headAccessory = name.equals("head")
                && (childName.equals("hat") || childName.equals("beak") || childName.equals("red_thing"));
            this.add(child.getValue(), name.equals("root") || headAccessory ? childName : name + "." + childName);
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
