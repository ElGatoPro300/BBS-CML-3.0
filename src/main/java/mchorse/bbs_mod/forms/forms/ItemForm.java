package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.forms.values.ValueModelTransformationMode;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.mc.ValueItemStack;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.registry.Registries;

public class ItemForm extends Form
{
    public static final String GLINT_OVERRIDE_NBT = "bbs_render_glint";

    public static final int GLINT_AUTO = 0;
    public static final int GLINT_ON = 1;
    public static final int GLINT_OFF = 2;

    public final ValueItemStack stack = new ValueItemStack("item_stack");
    public final ValueModelTransformationMode modelTransform = new ValueModelTransformationMode("modelTransform", ModelTransformationMode.NONE);
    public final ValueColor color = new ValueColor("color", Color.white());
    public final ValueBoolean using = new ValueBoolean("using", false);
    public final ValueFloat useProgress = new ValueFloat("use_progress", 0F, 0F, 1F);
    public final ValueInt customModelData = new ValueInt("custom_model_data", -1);
    public final ValueInt glint = new ValueInt("glint", GLINT_AUTO, GLINT_AUTO, GLINT_OFF);
    public final ValueBoolean emitLight = new ValueBoolean("emit_light", false);
    public final ValueInt lightIntensity = new ValueInt("light_intensity", 15, 0, 15);

    public ItemForm()
    {
        this.add(this.stack);
        this.add(this.modelTransform);
        this.add(this.color);
        this.add(this.using);
        this.add(this.useProgress);
        this.add(this.customModelData);
        this.add(this.glint);
        this.add(this.emitLight);
        this.add(this.lightIntensity);
    }

    @Override
    protected String getDefaultDisplayName()
    {
        return Registries.ITEM.getId(this.stack.get().getItem()).toString();
    }
}
