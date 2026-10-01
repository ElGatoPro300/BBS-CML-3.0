package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

/**
 * StructureForm
 *
 * Domain model representing a Minecraft structure (NBT template).
 * Holds properties for structure file ID, biome tinting, light emission,
 * fluid rendering, and collision settings.
 */
public class StructureForm extends Form
{
    public final ValueString structure = new ValueString("structure", "assets:tree");
    public final ValueString biome = new ValueString("biome", "minecraft:plains");
    public final ValueColor color = new ValueColor("color", Color.white());
    public final ValueBoolean emitLight = new ValueBoolean("emit_light", false);
    public final ValueInt lightIntensity = new ValueInt("light_intensity", 15);
    public final ValueBoolean tintBlockEntities = new ValueBoolean("tint_block_entities", false);
    public final ValueBoolean renderFluid = new ValueBoolean("render_fluid", false);
    public final ValueBoolean solidHitbox = new ValueBoolean("solid_hitbox", false);

    public StructureForm()
    {
        super();

        this.add(this.structure);
        this.add(this.biome);
        this.add(this.color);
        this.add(this.emitLight);
        this.add(this.lightIntensity);

        this.tintBlockEntities.invisible();
        this.add(this.tintBlockEntities);

        this.renderFluid.invisible();
        this.add(this.renderFluid);

        this.solidHitbox.invisible();
        this.add(this.solidHitbox);
    }

    @Override
    protected String getDefaultDisplayName()
    {
        String id = this.structure.get();

        if (id == null || id.isEmpty())
        {
            return "Structure";
        }

        int slash = Math.max(id.lastIndexOf('/'), id.lastIndexOf('\\'));
        int colon = id.lastIndexOf(':');
        int sep = Math.max(slash, colon);
        String name = sep >= 0 ? id.substring(sep + 1) : id;

        return name.toLowerCase().endsWith(".nbt") ? name.substring(0, name.length() - 4) : name;
    }
}
