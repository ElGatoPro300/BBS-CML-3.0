package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules;
import mchorse.bbs_mod.settings.values.ui.ValueMobCaptureConditions;

import java.util.HashSet;
import java.util.Set;

/**
 * The choices made in the mob capture overlay for one take: which mobs, with which conditions.
 * Held until the recording starts; the conditions are remembered in the recording preferences.
 */
public class MobCaptureSetup
{
    /** The setup of the overlay that waits for the recording to start, if any. */
    public static MobCaptureSetup pending;

    public boolean captureMobs = true;
    public boolean capturePlayers = true;
    public boolean playerNametags = false;
    public boolean playerModelForms = false;
    public boolean recordSounds = false;
    public boolean recordRopes = true;
    public boolean recordOrbs = true;
    public boolean recordParticleEffects = true;
    public boolean recordWorldParticles = true;
    /** The particle types recorded from the packets of the server, separated by commas; empty records every type. */
    public String worldParticleTypes = "";
    public double areaSize = 32D;
    public boolean usePlayerOrigin = true;
    public boolean includeHeight = false;
    public double originX;
    public double originY;
    public double originZ;

    /** The NBT keys that do not become tracks in this take (the list of the overlay). */
    public final Set<String> excludedNbtKeys = NbtKeyRules.defaultExcluded();
    public final Set<Integer> selectedEntityIds = new HashSet<>();
    /** The picked entities whose replay gets the vanilla mob playback. */
    public final Set<Integer> vanillaPlaybackEntityIds = new HashSet<>();

    public boolean shouldCapture()
    {
        return this.captureMobs && !this.selectedEntityIds.isEmpty();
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
        this.recordRopes = prefs.recordRopes.get();
        this.recordOrbs = prefs.recordOrbs.get();
        this.recordParticleEffects = prefs.recordParticleEffects.get();
        this.recordWorldParticles = prefs.recordWorldParticles.get();
        this.worldParticleTypes = prefs.worldParticleTypes.get();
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
        prefs.recordRopes.set(this.recordRopes);
        prefs.recordOrbs.set(this.recordOrbs);
        prefs.recordParticleEffects.set(this.recordParticleEffects);
        prefs.recordWorldParticles.set(this.recordWorldParticles);
        prefs.worldParticleTypes.set(this.worldParticleTypes);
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
