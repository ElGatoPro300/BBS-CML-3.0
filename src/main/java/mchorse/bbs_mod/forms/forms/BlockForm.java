package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.mc.ValueBlockState;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.core.registries.BuiltInRegistries;

public class BlockForm extends Form
{
    public final ValueBlockState blockState = new ValueBlockState("block_state");
    public final ValueColor color = new ValueColor("color", Color.white());
    public final ValueString biome = new ValueString("biome", "");
    public final ValueBoolean emitLight = new ValueBoolean("emit_light", false);
    public final ValueInt lightIntensity = new ValueInt("light_intensity", 15, 0, 15);
    public final ValueBoolean renderFluid = new ValueBoolean("render_fluid", true);
    public final ValueFloat destroyStage = new ValueFloat("destroy_stage", 0F, 0F, 10F);
    public final ValueString blockEntityNbt = new ValueString("block_entity_nbt", "");
    public final ValueFloat openProgress = new ValueFloat("open_progress", 0F, 0F, 1F);

    public final ValueInt repeatX = new ValueInt("repeat_x", 1, 1, 64);
    public final ValueInt repeatY = new ValueInt("repeat_y", 1, 1, 64);
    public final ValueInt repeatZ = new ValueInt("repeat_z", 1, 1, 64);
    public final ValueBoolean repeatSymmetricX = new ValueBoolean("repeat_symmetric_x", false);
    public final ValueBoolean repeatSymmetricY = new ValueBoolean("repeat_symmetric_y", false);
    public final ValueBoolean repeatSymmetricZ = new ValueBoolean("repeat_symmetric_z", false);
    public final ValueFloat repeatSpacing = new ValueFloat("repeat_spacing", 0F, 0F, 16F);
    public final ValueBoolean repeatHollow = new ValueBoolean("repeat_hollow", false);
    /** Each copy of a block with several models shows one of them, as in the world. */
    public final ValueBoolean randomModels = new ValueBoolean("random_models", false);

    public BlockForm()
    {
        this.add(this.blockState);
        this.add(this.color);
        this.add(this.biome);
        this.add(this.emitLight);
        this.add(this.lightIntensity);

        this.renderFluid.invisible();
        this.add(this.renderFluid);

        this.add(this.destroyStage);

        this.blockEntityNbt.invisible();
        this.add(this.blockEntityNbt);

        this.add(this.openProgress);

        this.add(this.repeatX);
        this.add(this.repeatY);
        this.add(this.repeatZ);

        this.repeatSymmetricX.invisible();
        this.add(this.repeatSymmetricX);

        this.repeatSymmetricY.invisible();
        this.add(this.repeatSymmetricY);

        this.repeatSymmetricZ.invisible();
        this.add(this.repeatSymmetricZ);

        this.add(this.repeatSpacing);

        this.repeatHollow.invisible();
        this.add(this.repeatHollow);

        this.randomModels.invisible();
        this.add(this.randomModels);
    }

    @Override
    protected String getDefaultDisplayName()
    {
        return BuiltInRegistries.BLOCK.getKey(this.blockState.get().getBlock()).toString();
    }
}
