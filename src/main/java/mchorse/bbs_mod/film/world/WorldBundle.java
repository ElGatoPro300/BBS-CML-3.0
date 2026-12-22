package mchorse.bbs_mod.film.world;

import mchorse.bbs_mod.data.types.MapType;

/** What a project export adds when the world is baked: the schematic file and the {@code world} section of the manifest. */
public record WorldBundle(String path, byte[] schematic, MapType section)
{
    /* Where the schematic goes inside the archive assets; it is declared in the manifest like any other asset. */
    public static final String SCHEMATIC_PATH = "world/world.schem";
}
