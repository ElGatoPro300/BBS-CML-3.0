package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.values.ui.ValueMobCaptureConditions;

/**
 * What a take records of the player and of what happens around them, whether it captures entities or not. The choices are saved in the
 * recording preferences; a take reads them once, when it starts. They also cover the entities that are captured (the lead of a mob, its
 * swirls of potion).
 *
 * @param worldParticleTypes the particle types recorded from the packets of the server, separated by commas; empty records every type
 * @param excludeParticleTypes whether those types are the ones left out, and not the only ones recorded
 */
public record PlayerCaptureSetup(boolean ropes, boolean orbs, boolean particleEffects, boolean worldParticles, String worldParticleTypes, boolean excludeParticleTypes)
{
    /** What is recorded before anything is chosen. */
    public static final PlayerCaptureSetup DEFAULT = new PlayerCaptureSetup(true, true, true, true, "", false);

    /** The saved choices. */
    public static PlayerCaptureSetup saved()
    {
        ValueMobCaptureConditions prefs = BBSSettings.recordingMobCaptureConditions;

        return prefs == null ? DEFAULT : new PlayerCaptureSetup(prefs.recordRopes.get(), prefs.recordOrbs.get(),
            prefs.recordParticleEffects.get(), prefs.recordWorldParticles.get(), prefs.particleTypes().get(), prefs.excludeParticleTypes.get());
    }
}
