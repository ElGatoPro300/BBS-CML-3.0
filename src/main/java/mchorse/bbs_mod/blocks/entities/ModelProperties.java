package mchorse.bbs_mod.blocks.entities;

import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryWrapper;

import java.util.EnumMap;
import java.util.Map;

public class ModelProperties implements IMapSerializable
{
    /** The equipment slots a model block carries, with the key each is saved under. */
    private static final Map<EquipmentSlot, String> EQUIPMENT_KEYS = new EnumMap<>(EquipmentSlot.class);

    static
    {
        EQUIPMENT_KEYS.put(EquipmentSlot.MAINHAND, "item_main_hand");
        EQUIPMENT_KEYS.put(EquipmentSlot.OFFHAND, "item_off_hand");
        EQUIPMENT_KEYS.put(EquipmentSlot.HEAD, "item_head");
        EQUIPMENT_KEYS.put(EquipmentSlot.CHEST, "item_chest");
        EQUIPMENT_KEYS.put(EquipmentSlot.LEGS, "item_legs");
        EQUIPMENT_KEYS.put(EquipmentSlot.FEET, "item_feet");
    }

    private final Map<EquipmentSlot, ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);

    private Form form;
    private Form formThirdPerson;
    private Form formInventory;
    private Form formFirstPerson;

    private final Transform transform = new Transform();
    private final Transform transformThirdPerson = new Transform();
    private final Transform transformInventory = new Transform();
    private final Transform transformFirstPerson = new Transform();

    private boolean enabled = true;
    private boolean global;
    private boolean shadow;
    private boolean lookAt;
    private boolean chromaSky;
    private boolean hitbox;
    private boolean localLighting = true;
    private int lightLevel;
    private float hardness;

    public Form getForm()
    {
        return this.form;
    }

    protected Form processForm(Form form)
    {
        if (form != null)
        {
            form.playMain();
        }

        return form;
    }

    public void setForm(Form form)
    {
        this.form = this.processForm(form);
    }

    public Form getFormThirdPerson()
    {
        return this.formThirdPerson;
    }

    public void setFormThirdPerson(Form form)
    {
        this.formThirdPerson = this.processForm(form);
    }

    public Form getFormInventory()
    {
        return this.formInventory;
    }

    public void setFormInventory(Form form)
    {
        this.formInventory = this.processForm(form);
    }

    public Form getFormFirstPerson()
    {
        return this.formFirstPerson;
    }

    public void setFormFirstPerson(Form form)
    {
        this.formFirstPerson = this.processForm(form);
    }

    public Transform getTransform()
    {
        return this.transform;
    }

    public Transform getTransformThirdPerson()
    {
        return this.transformThirdPerson;
    }

    public Transform getTransformInventory()
    {
        return this.transformInventory;
    }

    public Transform getTransformFirstPerson()
    {
        return this.transformFirstPerson;
    }

    /** What the model wears or holds in the slot; never {@code null}, empty when nothing is equipped. */
    public ItemStack getEquipment(EquipmentSlot slot)
    {
        return this.equipment.getOrDefault(slot, ItemStack.EMPTY);
    }

    public void setEquipment(EquipmentSlot slot, ItemStack stack)
    {
        if (stack == null || stack.isEmpty())
        {
            this.equipment.remove(slot);
        }
        else
        {
            this.equipment.put(slot, stack.copy());
        }
    }

    public boolean isEnabled()
    {
        return this.enabled;
    }

    public void setEnabled(boolean enabled)
    {
        this.enabled = enabled;
    }

    public boolean isGlobal()
    {
        return this.global;
    }

    public void setGlobal(boolean global)
    {
        this.global = global;
    }

    public boolean isShadow()
    {
        return this.shadow;
    }

    public void setShadow(boolean shadow)
    {
        this.shadow = shadow;
    }

    public boolean isLookAt()
    {
        return this.lookAt;
    }

    /** Whether this block is still drawn while chroma sky hides the terrain. */
    public boolean isChromaSky()
    {
        return this.chromaSky;
    }

    public void setChromaSky(boolean chromaSky)
    {
        this.chromaSky = chromaSky;
    }

    public void setLookAt(boolean lookAt)
    {
        this.lookAt = lookAt;
    }

    /** Whether the block collides with entities, using the hitbox of its form. */
    public boolean isHitbox()
    {
        return this.hitbox;
    }

    public void setHitbox(boolean hitbox)
    {
        this.hitbox = hitbox;
    }

    /** Whether the world light is sampled at the offset of the form instead of at the block. */
    public boolean isLocalLighting()
    {
        return this.localLighting;
    }

    public void setLocalLighting(boolean localLighting)
    {
        this.localLighting = localLighting;
    }

    /** The light the block emits, from 0 to 15. */
    public int getLightLevel()
    {
        return this.lightLevel;
    }

    public void setLightLevel(int lightLevel)
    {
        this.lightLevel = Math.max(0, Math.min(15, lightLevel));
    }

    /** The hardness stored on the block, from 0 to 50 (the block picker copies it from the block it replaces). */
    public float getHardness()
    {
        return this.hardness;
    }

    public void setHardness(float hardness)
    {
        this.hardness = Math.max(0F, Math.min(50F, hardness));
    }

    public Form getForm(ModelTransformationMode mode)
    {
        Form form = this.form;

        if (mode == ModelTransformationMode.GUI && this.formInventory != null)
        {
            form = this.formInventory;
        }
        else if ((mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND) && this.formThirdPerson != null)
        {
            form = this.formThirdPerson;
        }
        else if ((mode == ModelTransformationMode.FIRST_PERSON_LEFT_HAND || mode == ModelTransformationMode.FIRST_PERSON_RIGHT_HAND) && this.formFirstPerson != null)
        {
            form = this.formFirstPerson;
        }

        return form;
    }

    public Transform getTransform(ModelTransformationMode mode)
    {
        Transform transform = this.transformThirdPerson;

        if (mode == ModelTransformationMode.GUI)
        {
            transform = this.transformInventory;
        }
        else if (mode == ModelTransformationMode.FIRST_PERSON_LEFT_HAND || mode == ModelTransformationMode.FIRST_PERSON_RIGHT_HAND)
        {
            transform = this.transformFirstPerson;
        }
        else if (mode == ModelTransformationMode.GROUND)
        {
            transform = this.transform;
        }

        return transform;
    }

    @Override
    public void fromData(MapType data)
    {
        this.fromData(data, null);
    }

    /** @param registries where the stacks decode their registry-backed components; {@code null} uses the ones of the thread */
    public void fromData(MapType data, RegistryWrapper.WrapperLookup registries)
    {
        this.form = this.processForm(FormUtils.fromData(data.getMap("form")));
        this.formThirdPerson = this.processForm(FormUtils.fromData(data.getMap("formThirdPerson")));
        this.formInventory = this.processForm(FormUtils.fromData(data.getMap("formInventory")));
        this.formFirstPerson = this.processForm(FormUtils.fromData(data.getMap("formFirstPerson")));

        this.transform.fromData(data.getMap("transform"));
        this.transformThirdPerson.fromData(data.getMap("transformThirdPerson"));
        this.transformInventory.fromData(data.getMap("transformInventory"));
        this.transformFirstPerson.fromData(data.getMap("transformFirstPerson"));

        for (Map.Entry<EquipmentSlot, String> entry : EQUIPMENT_KEYS.entrySet())
        {
            this.setEquipment(entry.getKey(), data.has(entry.getValue()) ? KeyframeFactories.ITEM_STACK.fromData(data.get(entry.getValue()), registries) : ItemStack.EMPTY);
        }

        if (data.has("enabled")) this.enabled = data.getBool("enabled");
        this.shadow = data.getBool("shadow");
        this.global = data.getBool("global");
        this.lookAt = data.getBool("look_at");
        this.chromaSky = data.getBool("chroma_sky");
        this.hitbox = data.getBool("hitbox");
        this.localLighting = !data.has("local_lighting") || data.getBool("local_lighting");
        this.setLightLevel(data.getInt("light_level"));
        this.setHardness(data.getFloat("hardness", 0F));
    }

    @Override
    public void toData(MapType data)
    {
        this.toData(data, null);
    }

    public MapType toData(RegistryWrapper.WrapperLookup registries)
    {
        MapType map = new MapType();

        this.toData(map, registries);

        return map;
    }

    /** @param registries where the stacks encode their registry-backed components; {@code null} uses the ones of the thread */
    public void toData(MapType data, RegistryWrapper.WrapperLookup registries)
    {
        data.put("form", FormUtils.toData(this.form));
        data.put("formThirdPerson", FormUtils.toData(this.formThirdPerson));
        data.put("formInventory", FormUtils.toData(this.formInventory));
        data.put("formFirstPerson", FormUtils.toData(this.formFirstPerson));

        data.put("transform", this.transform.toData());
        data.put("transformThirdPerson", this.transformThirdPerson.toData());
        data.put("transformInventory", this.transformInventory.toData());
        data.put("transformFirstPerson", this.transformFirstPerson.toData());

        for (Map.Entry<EquipmentSlot, String> entry : EQUIPMENT_KEYS.entrySet())
        {
            ItemStack stack = this.getEquipment(entry.getKey());

            if (!stack.isEmpty())
            {
                data.put(entry.getValue(), KeyframeFactories.ITEM_STACK.toData(stack, registries));
            }
        }

        data.putBool("enabled", this.enabled);
        data.putBool("shadow", this.shadow);
        data.putBool("global", this.global);
        data.putBool("look_at", this.lookAt);
        data.putBool("chroma_sky", this.chromaSky);
        data.putBool("hitbox", this.hitbox);
        data.putBool("local_lighting", this.localLighting);
        data.putInt("light_level", this.lightLevel);
        data.putFloat("hardness", this.hardness);
    }

    public void update(IEntity entity)
    {
        for (EquipmentSlot slot : EQUIPMENT_KEYS.keySet())
        {
            entity.setEquipmentStack(slot, this.getEquipment(slot).copy());
        }

        if (this.form != null)
        {
            this.form.update(entity);
        }

        if (this.formThirdPerson != null)
        {
            this.formThirdPerson.update(entity);
        }

        if (this.formInventory != null)
        {
            this.formInventory.update(entity);
        }

        if (this.formFirstPerson != null)
        {
            this.formFirstPerson.update(entity);
        }
    }
}
