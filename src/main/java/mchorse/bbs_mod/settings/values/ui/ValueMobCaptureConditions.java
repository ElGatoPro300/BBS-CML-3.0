package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/**
 * Last choices of the Conditions tab of the mob capture overlay. Hidden from the settings
 * screen and saved with the recording preferences, so the overlay opens as it was left.
 */
public class ValueMobCaptureConditions extends ValueGroup
{
    public final ValueBoolean capturePlayers = new ValueBoolean("capture_players", true);
    public final ValueBoolean playerNametags = new ValueBoolean("player_nametags", false);
    public final ValueBoolean playerModelForms = new ValueBoolean("player_model_forms", false);
    public final ValueBoolean recordSounds = new ValueBoolean("record_sounds", false);
    public final ValueBoolean recordNewEntities = new ValueBoolean("record_new_entities", true);
    /** Whether only the included types of new entities are recorded, and not every one but the excluded. */
    public final ValueBoolean includeEntityTypes = new ValueBoolean("include_entity_types", false);
    public final ValueStringKeys excludedEntityTypes = new ValueStringKeys("excluded_entity_types");
    public final ValueStringKeys includedEntityTypes = new ValueStringKeys("included_entity_types");
    public final ValueInt maxNewEntities = new ValueInt("max_new_entities", 0, 0, MobCaptureSetup.MAX_NEW_ENTITIES);
    public final ValueBoolean recordRopes = new ValueBoolean("record_ropes", true);
    public final ValueBoolean recordOrbs = new ValueBoolean("record_orbs", true);
    public final ValueBoolean recordParticleEffects = new ValueBoolean("record_particle_effects", true);
    public final ValueBoolean recordWorldParticles = new ValueBoolean("record_world_particles", true);
    /** The particle types the packets of the server are recorded for, separated by commas; empty records every type. */
    public final ValueString worldParticleTypes = new ValueString("world_particle_types", "");
    /** Whether the types of {@link #excludedParticleTypes} are left out, and not only the ones of {@link #worldParticleTypes} recorded. */
    public final ValueBoolean excludeParticleTypes = new ValueBoolean("exclude_world_particle_types", false);
    public final ValueString excludedParticleTypes = new ValueString("excluded_world_particle_types", "");
    /** The NBT keys that the capture does not record as tracks, as the overlay leaves them. */
    public final ValueStringKeys excludedNbtKeys = new ValueStringKeys("excluded_nbt_keys", NbtKeyRules.defaultExcluded());
    public final ValueDouble areaSize = new ValueDouble("area_size", 32D, 16D, 256D);
    public final ValueBoolean usePlayerOrigin = new ValueBoolean("use_player_origin", true);
    public final ValueBoolean includeHeight = new ValueBoolean("include_height", false);
    public final ValueDouble originX = new ValueDouble("origin_x", 0D);
    public final ValueDouble originY = new ValueDouble("origin_y", 0D);
    public final ValueDouble originZ = new ValueDouble("origin_z", 0D);

    public ValueMobCaptureConditions(String id)
    {
        super(id);

        this.add(this.capturePlayers);
        this.add(this.playerNametags);
        this.add(this.playerModelForms);
        this.add(this.recordSounds);
        this.add(this.recordNewEntities);
        this.add(this.includeEntityTypes);
        this.add(this.excludedEntityTypes);
        this.add(this.includedEntityTypes);
        this.add(this.maxNewEntities);
        this.add(this.recordRopes);
        this.add(this.recordOrbs);
        this.add(this.recordParticleEffects);
        this.add(this.recordWorldParticles);
        this.add(this.worldParticleTypes);
        this.add(this.excludeParticleTypes);
        this.add(this.excludedParticleTypes);
        this.add(this.excludedNbtKeys);
        this.add(this.areaSize);
        this.add(this.usePlayerOrigin);
        this.add(this.includeHeight);
        this.add(this.originX);
        this.add(this.originY);
        this.add(this.originZ);
    }

    /** The particle types of the current mode: each one has its own, as the same list would mean the opposite. */
    public ValueString particleTypes()
    {
        return this.excludeParticleTypes.get() ? this.excludedParticleTypes : this.worldParticleTypes;
    }
}
