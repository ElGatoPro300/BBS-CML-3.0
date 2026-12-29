package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.colors.Color;

/**
 * StructureForm
 *
 * Domain model representing a Minecraft structure template (.nbt, .schem, .litematic).
 * Holds properties for structure file ID, palette/block overrides, biome tinting,
 * lighting/sky occlusion, fluid rendering, entities, reveal/slicing animation, and collision.
 */
public class StructureForm extends Form
{
    public static final int REVEAL_AXIS_Y = 0;
    public static final int REVEAL_AXIS_X = 1;
    public static final int REVEAL_AXIS_Z = 2;
    public static final int REVEAL_AXIS_ORDER = 3;

    public final ValueString structure = new ValueString("structure", "assets:tree");
    public final ValueString biome = new ValueString("biome", "minecraft:plains");
    public final ValueColor color = new ValueColor("color", Color.white());
    public final ValueBoolean emitLight = new ValueBoolean("emit_light", false);
    public final ValueInt lightIntensity = new ValueInt("light_intensity", 15, 0, 15);
    public final ValueBoolean tintBlockEntities = new ValueBoolean("tint_block_entities", false);
    public final ValueBoolean renderFluid = new ValueBoolean("render_fluid", false);
    public final ValueBoolean solidHitbox = new ValueBoolean("solid_hitbox", false);

    public final ValueInt paletteIndex = new ValueInt("palette_index", 0, 0, 256);
    public final ValueString blockOverrides = new ValueString("block_overrides", "");
    /** The blocks that are not drawn, because they are body parts (see {@code StructureHidden}). */
    public final ValueString hiddenBlocks = new ValueString("hidden_blocks", "");
    public final ValueBoolean skyOcclusion = new ValueBoolean("sky_occlusion", false);
    public final ValueBoolean animateBlockEntities = new ValueBoolean("animate_block_entities", true);
    public final ValueBoolean renderEntities = new ValueBoolean("render_entities", false);

    public final ValueInt repeatX = new ValueInt("repeat_x", 1, 1, 64);
    public final ValueInt repeatY = new ValueInt("repeat_y", 1, 1, 64);
    public final ValueInt repeatZ = new ValueInt("repeat_z", 1, 1, 64);

    public final ValueFloat revealProgress = new ValueFloat("reveal_progress", 1F, 0F, 1F);
    public final ValueInt revealAxis = new ValueInt("reveal_axis", REVEAL_AXIS_Y, REVEAL_AXIS_Y, REVEAL_AXIS_ORDER);
    public final ValueBoolean capCutFaces = new ValueBoolean("cap_cut_faces", false);
    public final ValueFloat clipMinX = new ValueFloat("clip_min_x", 0F, 0F, 1F);
    public final ValueFloat clipMinY = new ValueFloat("clip_min_y", 0F, 0F, 1F);
    public final ValueFloat clipMinZ = new ValueFloat("clip_min_z", 0F, 0F, 1F);
    public final ValueFloat clipMaxX = new ValueFloat("clip_max_x", 1F, 0F, 1F);
    public final ValueFloat clipMaxY = new ValueFloat("clip_max_y", 1F, 0F, 1F);
    public final ValueFloat clipMaxZ = new ValueFloat("clip_max_z", 1F, 0F, 1F);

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

        this.add(this.paletteIndex);

        this.blockOverrides.invisible();
        this.add(this.blockOverrides);

        this.hiddenBlocks.invisible();
        this.add(this.hiddenBlocks);

        this.skyOcclusion.invisible();
        this.add(this.skyOcclusion);

        this.animateBlockEntities.invisible();
        this.add(this.animateBlockEntities);

        this.renderEntities.invisible();
        this.add(this.renderEntities);

        this.add(this.repeatX);
        this.add(this.repeatY);
        this.add(this.repeatZ);

        this.add(this.revealProgress);
        this.add(this.revealAxis);

        this.capCutFaces.invisible();
        this.add(this.capCutFaces);

        this.add(this.clipMinX);
        this.add(this.clipMinY);
        this.add(this.clipMinZ);
        this.add(this.clipMaxX);
        this.add(this.clipMaxY);
        this.add(this.clipMaxZ);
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
        String lower = name.toLowerCase();

        if (lower.endsWith(".nbt"))
        {
            return name.substring(0, name.length() - 4);
        }

        if (lower.endsWith(".schem"))
        {
            return name.substring(0, name.length() - 6);
        }

        if (lower.endsWith(".litematic"))
        {
            return name.substring(0, name.length() - 10);
        }

        return name;
    }
}
