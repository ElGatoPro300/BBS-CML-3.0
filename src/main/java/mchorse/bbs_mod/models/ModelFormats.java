package mchorse.bbs_mod.models;

import java.util.List;
import java.util.Locale;

/** Shared discovery/import/reload suffixes. SNB is detected by its JSON marker, not a new suffix. */
public final class ModelFormats
{
    public static final List<String> SUFFIXES = List.of(".bbs.json", ".geo.json", ".bobj", ".obj", ".vox", ".fbx", ".gltf", ".glb", ".mimodel", ".miobject", ".bbmodel");

    private ModelFormats()
    {}

    public static boolean matches(String path)
    {
        String lower = path.toLowerCase(Locale.ROOT);

        for (String suffix : SUFFIXES)
        {
            if (lower.endsWith(suffix)) return true;
        }

        return false;
    }
}
