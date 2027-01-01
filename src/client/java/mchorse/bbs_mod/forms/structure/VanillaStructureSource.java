package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.utils.NaturalOrderComparator;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.VanillaPackResources;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Adapter that indexes and opens built-in Minecraft, datapack, and mod {@code .nbt}
 * structure templates without parsing NBT payloads during listing.
 *
 * <p>Uses the integrated server's {@link ResourceManager} when available (discovering vanilla,
 * datapack, and mod structures across all namespaces), and falls back to the client's
 * built-in {@link ServerPacksSource#createVanillaPackSource()} so vanilla structures stay
 * available on multiplayer servers as well.</p>
 */
public final class VanillaStructureSource
{
    private static final String DIR_SINGULAR = "structure";
    private static final String DIR_PLURAL = "structures";
    private static final String EXTENSION_NBT = ".nbt";

    private static VanillaPackResources fallbackPack;
    private static List<String> cachedIds;
    private static MinecraftServer cachedServer;

    public static void invalidate()
    {
        cachedIds = null;
        cachedServer = null;
    }

    /**
     * Return a cached, naturally sorted list of built-in / datapack structure IDs
     * (e.g. {@code minecraft:village/plains/houses/plains_small_house_1}).
     */
    public static List<String> getStructureIds()
    {
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();

        if (cachedIds != null && cachedServer == server)
        {
            return cachedIds;
        }

        Set<String> discovered = new LinkedHashSet<>();

        if (server != null)
        {
            collectFromResourceManager(server.getResourceManager(), discovered);
        }

        if (discovered.isEmpty())
        {
            collectFromFallbackPack(discovered);
        }

        List<String> sorted = new ArrayList<>(discovered);

        sorted.sort((a, b) -> NaturalOrderComparator.compare(true, a, b));

        cachedServer = server;
        cachedIds = Collections.unmodifiableList(sorted);

        return cachedIds;
    }

    /**
     * Open an {@link InputStream} for a built-in / datapack structure template.
     * Caller owns closing the returned stream.
     */
    public static InputStream openStream(String namespace, String pathWithExt) throws IOException
    {
        if (namespace == null || namespace.isEmpty() || pathWithExt == null || pathWithExt.isEmpty())
        {
            return null;
        }

        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();

        if (server != null)
        {
            InputStream stream = openFromResourceManager(server.getResourceManager(), namespace, pathWithExt);

            if (stream != null)
            {
                return stream;
            }
        }

        return openFromFallbackPack(namespace, pathWithExt);
    }

    private static void collectFromResourceManager(ResourceManager manager, Set<String> out)
    {
        if (manager == null)
        {
            return;
        }

        collectDirectory(manager, DIR_SINGULAR, out);
        collectDirectory(manager, DIR_PLURAL, out);
    }

    private static void collectDirectory(ResourceManager manager, String directory, Set<String> out)
    {
        try
        {
            Map<ResourceLocation, Resource> resources = manager.listResources(
                directory,
                (id) -> id.getPath().toLowerCase(Locale.ROOT).endsWith(EXTENSION_NBT)
            );

            for (ResourceLocation id : resources.keySet())
            {
                String structureId = toStructureId(id, directory);

                if (structureId != null)
                {
                    out.add(structureId);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private static void collectFromFallbackPack(Set<String> out)
    {
        VanillaPackResources pack = getFallbackPack();

        if (pack == null)
        {
            return;
        }

        for (String namespace : pack.getNamespaces(PackType.SERVER_DATA))
        {
            collectPackDirectory(pack, namespace, DIR_SINGULAR, out);
            collectPackDirectory(pack, namespace, DIR_PLURAL, out);
        }
    }

    private static void collectPackDirectory(VanillaPackResources pack, String namespace, String directory, Set<String> out)
    {
        try
        {
            pack.listResources(PackType.SERVER_DATA, namespace, directory, (id, supplier) ->
            {
                if (id.getPath().toLowerCase(Locale.ROOT).endsWith(EXTENSION_NBT))
                {
                    String structureId = toStructureId(id, directory);

                    if (structureId != null)
                    {
                        out.add(structureId);
                    }
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private static InputStream openFromResourceManager(ResourceManager manager, String namespace, String pathWithExt) throws IOException
    {
        if (manager == null)
        {
            return null;
        }

        InputStream singular = tryOpenResource(manager, namespace, DIR_SINGULAR + "/" + pathWithExt);

        if (singular != null)
        {
            return singular;
        }

        return tryOpenResource(manager, namespace, DIR_PLURAL + "/" + pathWithExt);
    }

    private static InputStream tryOpenResource(ResourceManager manager, String namespace, String fullPath) throws IOException
    {
        ResourceLocation identifier = ResourceLocation.tryParse(namespace + ":" + fullPath);

        if (identifier == null)
        {
            return null;
        }

        Optional<Resource> resource = manager.getResource(identifier);

        return resource.isPresent() ? resource.get().open() : null;
    }

    private static InputStream openFromFallbackPack(String namespace, String pathWithExt) throws IOException
    {
        VanillaPackResources pack = getFallbackPack();

        if (pack == null)
        {
            return null;
        }

        InputStream singular = tryOpenPack(pack, namespace, DIR_SINGULAR + "/" + pathWithExt);

        if (singular != null)
        {
            return singular;
        }

        return tryOpenPack(pack, namespace, DIR_PLURAL + "/" + pathWithExt);
    }

    private static InputStream tryOpenPack(VanillaPackResources pack, String namespace, String fullPath) throws IOException
    {
        ResourceLocation identifier = ResourceLocation.tryParse(namespace + ":" + fullPath);

        if (identifier == null)
        {
            return null;
        }

        IoSupplier<InputStream> supplier = pack.getResource(PackType.SERVER_DATA, identifier);

        return supplier == null ? null : supplier.get();
    }

    private static VanillaPackResources getFallbackPack()
    {
        if (fallbackPack == null)
        {
            try
            {
                fallbackPack = ServerPacksSource.createVanillaPackSource();
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        return fallbackPack;
    }

    private static String toStructureId(ResourceLocation id, String directory)
    {
        String path = id.getPath();
        String prefix = directory + "/";

        if (!path.startsWith(prefix))
        {
            return null;
        }

        String relative = path.substring(prefix.length());

        if (relative.toLowerCase(Locale.ROOT).endsWith(EXTENSION_NBT))
        {
            relative = relative.substring(0, relative.length() - EXTENSION_NBT.length());
        }

        if (relative.isEmpty())
        {
            return null;
        }

        return id.getNamespace() + ":" + relative;
    }

    private VanillaStructureSource()
    {}
}
