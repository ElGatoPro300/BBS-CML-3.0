package mchorse.bbs_mod;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Stops the client before the game opens when a mod that BBS CML needs is missing.
 *
 * They are not in the "depends" of fabric.mod.json because Iris and Sodium only load
 * on the client: a dedicated server with BBS CML would refuse to start.
 */
public class BBSRequiredMods implements PreLaunchEntrypoint
{
    private static final Map<String, String> CLIENT_MODS = new LinkedHashMap<>();

    static
    {
        CLIENT_MODS.put("iris", "Iris");
        CLIENT_MODS.put("sodium", "Sodium");
    }

    /**
     * Names of the needed client mods that are not loaded, any version is valid
     */
    static List<String> findMissing(Predicate<String> isLoaded)
    {
        List<String> missing = new ArrayList<>();

        for (Map.Entry<String, String> entry : CLIENT_MODS.entrySet())
        {
            if (!isLoaded.test(entry.getKey()))
            {
                missing.add(entry.getValue());
            }
        }

        return missing;
    }

    @Override
    public void onPreLaunch()
    {
        FabricLoader loader = FabricLoader.getInstance();

        if (loader.getEnvironmentType() != EnvType.CLIENT)
        {
            return;
        }

        List<String> missing = findMissing(loader::isModLoaded);

        /* The loader shows this message in its error window, before the languages of BBS exist */
        if (!missing.isEmpty())
        {
            throw new IllegalStateException("BBS CML requires these mods, please install them: " + String.join(", ", missing));
        }
    }
}
