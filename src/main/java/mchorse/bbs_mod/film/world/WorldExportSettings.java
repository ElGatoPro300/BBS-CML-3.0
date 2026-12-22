package mchorse.bbs_mod.film.world;

import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/**
 * Per-film options of the world that a project export bakes next to the film. Disabled by default, so the
 * export of a film that never touched this behaves exactly as before and the group is not even saved.
 */
public final class WorldExportSettings extends ValueGroup
{
    /* The flag: the project export adds the schematic of the blocks the cameras see. */
    public final ValueBoolean enabled = new ValueBoolean("enabled", false);
    /* How far from a camera a block can still be seen, in blocks. */
    public final ValueInt maxDistance = new ValueInt("max_distance", 64, 8, 256);
    /* Blocks around the position of each replay that are kept even when no camera sees them. */
    public final ValueInt padding = new ValueInt("padding", 3, 0, 16);
    /* Hard cap of blocks in the schematic; past it the farthest ones are dropped, with a warning. */
    public final ValueInt maxBlocks = new ValueInt("max_blocks", 1_000_000, 1000, 8_000_000);
    /* Ticks between two camera samples (clip starts and ends are always sampled). */
    public final ValueInt sampleInterval = new ValueInt("sample_interval", 4, 1, 40);
    /* Keep the emitters whose light reaches a visible block, even when no camera sees them. */
    public final ValueBoolean includeLightSources = new ValueBoolean("include_light_sources", true);
    /* Keep the opaque blocks that shade the visible ones: the column up to the sky and the walls between lights and them. */
    public final ValueBoolean includeOccluders = new ValueBoolean("include_occluders", true);
    /* How far light is followed from an emitter, in blocks (the game's maximum is 15). */
    public final ValueInt lightRadius = new ValueInt("light_radius", 15, 1, 15);
    /* Whether the load point is the one below, instead of the block under the first replay. */
    public final ValueBoolean customPivot = new ValueBoolean("custom_pivot", false);
    public final ValueInt pivotX = new ValueInt("pivot_x", 0, -30_000_000, 30_000_000);
    public final ValueInt pivotY = new ValueInt("pivot_y", 0, -2048, 2047);
    public final ValueInt pivotZ = new ValueInt("pivot_z", 0, -30_000_000, 30_000_000);

    public WorldExportSettings()
    {
        super("world_export");

        this.add(this.enabled);
        this.add(this.maxDistance);
        this.add(this.padding);
        this.add(this.maxBlocks);
        this.add(this.sampleInterval);
        this.add(this.includeLightSources);
        this.add(this.includeOccluders);
        this.add(this.lightRadius);
        this.add(this.customPivot);
        this.add(this.pivotX);
        this.add(this.pivotY);
        this.add(this.pivotZ);
    }

    /** Whether any option differs from its default; a film with none keeps its document byte-identical. */
    public boolean isCustomized()
    {
        for (BaseValue value : this.getAll())
        {
            if (value instanceof BaseValueBasic<?> basic && !basic.isDefault())
            {
                return true;
            }
        }

        return false;
    }
}
