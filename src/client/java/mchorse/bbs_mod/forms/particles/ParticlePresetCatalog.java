package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.particles.preset.ParticlePreset;
import mchorse.bbs_mod.particles.preset.ParticlePresetFiles;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The particle presets there are: the ones that ship with the mod and any resource pack adds (the files under
 * {@code assets/<namespace>/particle_presets}), and the ones of the user, in the folder {@code presets/particles} of the settings, which add
 * to them and replace the one of the same id. It is read when it is asked for, so a file that was added is there the next time.
 */
public final class ParticlePresetCatalog
{
    /** The folder of the resources the presets are read from. */
    public static final String RESOURCES = "particle_presets";
    /** The folder of the user's presets, inside the settings. */
    public static final String USER_FOLDER = "presets/particles";

    /**
     * One preset of the catalog.
     *
     * @param id   the path of its file without the extension; for a namespace other than the one of the mod, with the namespace first
     * @param user whether it is a file of the user
     */
    public record Entry(String id, ParticlePreset preset, boolean user)
    {}

    /** @param problems one message for each file that was not read */
    public record Catalog(List<Entry> entries, List<String> problems)
    {}

    private ParticlePresetCatalog()
    {}

    public static Catalog load()
    {
        Map<String, Entry> entries = new TreeMap<>();
        List<String> problems = new ArrayList<>();

        readResources(entries, problems);

        ParticlePresetFiles.Loaded user = ParticlePresetFiles.readFolder(BBSMod.getSettingsPath(USER_FOLDER).toPath());

        user.presets().forEach((id, preset) -> entries.put(id, new Entry(id, preset, true)));
        problems.addAll(user.problems());

        return new Catalog(new ArrayList<>(entries.values()), problems);
    }

    private static void readResources(Map<String, Entry> entries, List<String> problems)
    {
        Map<ResourceLocation, Resource> found = Minecraft.getInstance().getResourceManager().listResources(RESOURCES, (id) -> id.getPath().endsWith(".json"));

        for (Map.Entry<ResourceLocation, Resource> file : found.entrySet())
        {
            ResourceLocation location = file.getKey();
            String path = location.getPath().substring(RESOURCES.length() + 1, location.getPath().length() - ".json".length());
            String id = location.getNamespace().equals(BBSMod.MOD_ID) ? path : location.getNamespace() + "/" + path;

            try (Reader reader = file.getValue().openAsReader())
            {
                ParticlePresetFiles.read(reader, id, problems).ifPresent((preset) -> entries.put(id, new Entry(id, preset, false)));
            }
            catch (IOException exception)
            {
                problems.add(id + ": " + exception.getMessage());
            }
        }
    }
}
