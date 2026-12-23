package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules;
import mchorse.bbs_mod.settings.values.ui.ValueMobCaptureConditions;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The choices made in the mob capture overlay about the entities of one take: which ones, with which conditions.
 * Held until the recording starts; the conditions are remembered in the recording preferences. What every take
 * records, with or without entities, is in {@link PlayerCaptureSetup}.
 */
public class MobCaptureSetup
{
    /** The highest limit of new entities that can be asked for. */
    public static final int MAX_NEW_ENTITIES = 10000;

    /** The setup of the overlay that waits for the recording to start, if any. */
    public static MobCaptureSetup pending;

    public boolean capturePlayers = true;
    public boolean playerNametags = false;
    public boolean playerModelForms = false;
    public boolean recordSounds = false;
    /** Whether the entities that appear during the take are captured too. */
    public boolean recordNewEntities = true;
    public EntityTypeFilter.Mode newEntityMode = EntityTypeFilter.Mode.EXCLUDE;
    /** How many of them at most; 0 for no limit. */
    public int maxNewEntities;
    public double areaSize = 32D;
    public boolean usePlayerOrigin = true;
    public boolean includeHeight = false;
    public double originX;
    public double originY;
    public double originZ;

    /** The NBT keys that do not become tracks in this take (the list of the overlay). */
    public final Set<String> excludedNbtKeys = NbtKeyRules.defaultExcluded();
    public final Set<UUID> selectedEntities = new HashSet<>();
    /** The picked entities whose replay gets the vanilla mob playback. */
    public final Set<UUID> vanillaPlaybackEntities = new HashSet<>();

    /** A list for each mode, as the same one would mean the opposite when the mode changes. */
    private final Set<String> excludedEntityTypes = new HashSet<>();
    private final Set<String> includedEntityTypes = new HashSet<>();

    /** The types chosen for the current mode, to be changed. */
    public Set<String> newEntityList()
    {
        return this.newEntityMode == EntityTypeFilter.Mode.INCLUDE ? this.includedEntityTypes : this.excludedEntityTypes;
    }

    public EntityTypeFilter newEntityTypes()
    {
        return new EntityTypeFilter(this.newEntityMode, this.newEntityList());
    }

    public boolean shouldCapture()
    {
        return !this.selectedEntities.isEmpty();
    }

    /** The area of the take, around the given point when the origin is the player. */
    public CaptureConditions area(double playerX, double playerY, double playerZ)
    {
        return this.usePlayerOrigin
            ? new CaptureConditions(this.areaSize, playerX, playerY, playerZ, this.includeHeight)
            : new CaptureConditions(this.areaSize, this.originX, this.originY, this.originZ, this.includeHeight);
    }

    public void loadFromPreferences()
    {
        ValueMobCaptureConditions prefs = BBSSettings.recordingMobCaptureConditions;

        if (prefs == null)
        {
            return;
        }

        this.capturePlayers = prefs.capturePlayers.get();
        this.playerNametags = prefs.playerNametags.get();
        this.playerModelForms = prefs.playerModelForms.get();
        this.recordSounds = prefs.recordSounds.get();
        this.recordNewEntities = prefs.recordNewEntities.get();
        this.newEntityMode = prefs.includeEntityTypes.get() ? EntityTypeFilter.Mode.INCLUDE : EntityTypeFilter.Mode.EXCLUDE;
        this.maxNewEntities = prefs.maxNewEntities.get();
        this.excludedEntityTypes.clear();
        this.excludedEntityTypes.addAll(prefs.excludedEntityTypes.get());
        this.includedEntityTypes.clear();
        this.includedEntityTypes.addAll(prefs.includedEntityTypes.get());
        this.areaSize = prefs.areaSize.get();
        this.usePlayerOrigin = prefs.usePlayerOrigin.get();
        this.includeHeight = prefs.includeHeight.get();
        this.originX = prefs.originX.get();
        this.originY = prefs.originY.get();
        this.originZ = prefs.originZ.get();
        this.excludedNbtKeys.clear();
        this.excludedNbtKeys.addAll(prefs.excludedNbtKeys.get());
    }

    public void saveToPreferences()
    {
        ValueMobCaptureConditions prefs = BBSSettings.recordingMobCaptureConditions;

        if (prefs == null)
        {
            return;
        }

        prefs.capturePlayers.set(this.capturePlayers);
        prefs.playerNametags.set(this.playerNametags);
        prefs.playerModelForms.set(this.playerModelForms);
        prefs.recordSounds.set(this.recordSounds);
        prefs.recordNewEntities.set(this.recordNewEntities);
        prefs.includeEntityTypes.set(this.newEntityMode == EntityTypeFilter.Mode.INCLUDE);
        prefs.maxNewEntities.set(this.maxNewEntities);
        prefs.excludedEntityTypes.set(new HashSet<>(this.excludedEntityTypes));
        prefs.includedEntityTypes.set(new HashSet<>(this.includedEntityTypes));
        prefs.areaSize.set(this.areaSize);
        prefs.usePlayerOrigin.set(this.usePlayerOrigin);
        prefs.includeHeight.set(this.includeHeight);

        /* The player origin overwrites the coordinates each time the overlay opens, so the last
         * custom point is only kept while the origin is a custom one */
        if (!this.usePlayerOrigin)
        {
            prefs.originX.set(this.originX);
            prefs.originY.set(this.originY);
            prefs.originZ.set(this.originZ);
        }
        prefs.excludedNbtKeys.set(new HashSet<>(this.excludedNbtKeys));
    }
}
