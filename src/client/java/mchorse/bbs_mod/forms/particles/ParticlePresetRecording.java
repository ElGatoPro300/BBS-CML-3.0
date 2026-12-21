package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.particles.preset.ParticlePreset;
import mchorse.bbs_mod.particles.preset.ParticlePresetFiles;
import mchorse.bbs_mod.particles.preset.ParticlePresetRecorder;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Record event: asks for a name and saves some emitters as a preset in the folder of the user, which the menu lists from then on. */
public final class ParticlePresetRecording
{
    private ParticlePresetRecording()
    {}

    /** Asks for the name of the preset, and saves the emitters under it; nothing happens when the name is left empty. */
    public static void ask(UIContext context, List<ParticlePreset.Emitter> emitters)
    {
        if (emitters.isEmpty())
        {
            return;
        }

        UIOverlay.addOverlay(context, new UIPromptOverlayPanel(UIKeys.PARTICLE_PRESETS_RECORD_TITLE, UIKeys.PARTICLE_PRESETS_RECORD_DESCRIPTION, (name) ->
        {
            if (!name.trim().isEmpty())
            {
                save(context, name, emitters);
            }
        }));
    }

    private static void save(UIContext context, String name, List<ParticlePreset.Emitter> emitters)
    {
        Path folder = BBSMod.getSettingsPath(ParticlePresetCatalog.USER_FOLDER).toPath();
        String id = ParticlePresetRecorder.freeId(ParticlePresetRecorder.idOf(name), (taken) -> Files.exists(folder.resolve(taken + ".json")));

        try
        {
            ParticlePresetFiles.save(folder, id, ParticlePresetRecorder.build("", name, emitters));
            context.notifyInfo(UIKeys.PARTICLE_PRESETS_RECORD_DONE.format(name.trim()));
        }
        catch (IOException exception)
        {
            context.notifyError(UIKeys.PARTICLE_PRESETS_RECORD_FAILED.format(exception.getMessage()));
        }
    }
}
