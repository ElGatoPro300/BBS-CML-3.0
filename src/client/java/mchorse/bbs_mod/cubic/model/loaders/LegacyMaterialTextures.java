package mchorse.bbs_mod.cubic.model.loaders;

import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.resources.Link;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Read-only migration of SNB's model-wide texture configuration and extracted material folders. */
final class LegacyMaterialTextures
{
    static Map<String, Link> read(ModelManager manager, String id, Link folder, Collection<Link> links) throws IOException
    {
        Map<String, Link> overrides = new HashMap<>();
        for (Link link : links)
        {
            String prefix = folder.combine("textures").path + "/";
            if (!link.path.startsWith(prefix) || !link.path.endsWith("/default.png")) continue;
            String name = link.path.substring(prefix.length(), link.path.length() - "/default.png".length());
            overrides.put(name, link);
        }
        Link config = folder.combine("bbs_fbx_materials.txt");
        if (!links.contains(config)) return overrides;
        manager.registerDependency(id, config);
        try (InputStream stream = manager.provider.getAsset(config))
        {
            for (String line : new String(stream.readAllBytes(), StandardCharsets.UTF_8).split("\n"))
            {
                int separator = line.indexOf('=');
                if (separator > 0 && !line.stripLeading().startsWith("#"))
                {
                    overrides.put(line.substring(0, separator).trim(), Link.create(line.substring(separator + 1).trim()));
                }
            }
        }
        return overrides;
    }

    private LegacyMaterialTextures()
    {}
}
