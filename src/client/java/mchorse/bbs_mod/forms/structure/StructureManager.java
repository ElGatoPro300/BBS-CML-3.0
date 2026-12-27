package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.forms.structure.io.StructureFormatParsers;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.StructureSaver;
import mchorse.bbs_mod.utils.resources.StructureIds;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.io.InputStream;
import java.lang.ref.SoftReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * StructureManager
 *
 * Discovers, loads, caches, and provides structure data (.nbt, .schem, .litematic)
 * from both world saves and BBS assets packs.
 */
public class StructureManager
{
    private static final Map<String, SoftReference<StructureRenderData>> CACHE = new HashMap<>();
    private static final Set<String> FAILED = new HashSet<>();

    private static StructureRenderData preview;

    private static final String PREVIEW_PREFIX = "bbs:preview/";

    private static int previews;
    private static MinecraftServer lastServer;
    private static int generation;

    public static void setPreview(StructureRenderData data)
    {
        preview = data;
    }

    public static String nextPreviewId()
    {
        return PREVIEW_PREFIX + (++previews);
    }

    public static int getGeneration()
    {
        checkServer();

        return generation;
    }

    public static void invalidate()
    {
        CACHE.clear();
        FAILED.clear();
        VanillaStructureSource.invalidate();

        generation += 1;
    }

    public static void reload()
    {
        invalidate();
        BakedStructure.invalidateAll();
        StructureCollisionData.clearCache();
    }

    private static void checkServer()
    {
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();

        if (server != lastServer)
        {
            lastServer = server;

            invalidate();
        }
    }

    private static Path getGeneratedPath()
    {
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();

        return server == null ? null : server.getWorldPath(LevelResource.GENERATED_DIR);
    }

    public static File getAssetsFolder()
    {
        return BBSMod.getAssetsPath(StructureSaver.ASSETS_FOLDER);
    }

    public static String assetId(String path)
    {
        return StructureIds.ASSETS_PREFIX + path;
    }

    public static List<String> getStructureIds()
    {
        checkServer();

        List<String> ids = new ArrayList<>();

        collectAssetIds(ids);
        collectWorldIds(ids);

        return ids;
    }

    public static List<String> getMinecraftStructureIds()
    {
        checkServer();

        return VanillaStructureSource.getStructureIds();
    }

    private static void collectAssetIds(List<String> ids)
    {
        for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets(StructureSaver.ASSETS_FOLDER)))
        {
            if (StructureIds.isSupportedFile(link.path))
            {
                ids.add(StructureIds.assetId(link.path));
            }
        }
    }

    private static void collectWorldIds(List<String> ids)
    {
        Path generated = getGeneratedPath();

        if (generated == null || !Files.isDirectory(generated))
        {
            return;
        }

        try (Stream<Path> namespaces = Files.list(generated))
        {
            namespaces.filter(Files::isDirectory).forEach((namespace) ->
            {
                Path structures = namespace.resolve("structures");

                if (!Files.isDirectory(structures))
                {
                    return;
                }

                try (Stream<Path> files = Files.walk(structures))
                {
                    files.filter((p) -> StructureIds.isSupportedFile(p.getFileName().toString())).forEach((file) ->
                    {
                        String relative = structures.relativize(file).toString().replace('\\', '/');

                        ids.add(namespace.getFileName() + ":" + StructureIds.stripDefaultExtension(relative));
                    });
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static StructureRenderData get(String id)
    {
        checkServer();

        if (id != null && id.startsWith(PREVIEW_PREFIX))
        {
            return preview != null && preview.id.equals(id) ? preview : null;
        }

        if (id == null || id.isEmpty() || FAILED.contains(id))
        {
            return null;
        }

        SoftReference<StructureRenderData> cached = CACHE.get(id);
        StructureRenderData data = cached == null ? null : cached.get();

        if (data != null)
        {
            return data;
        }

        try
        {
            data = load(id);

            if (data != null)
            {
                CACHE.put(id, new SoftReference<>(data));

                return data;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        FAILED.add(id);

        return null;
    }

    private static String getNamespace(String id)
    {
        int colon = id.indexOf(':');

        return colon >= 0 ? id.substring(0, colon) : "minecraft";
    }

    private static String getPath(String id)
    {
        return StructureIds.withExtension(id.substring(id.indexOf(':') + 1));
    }

    /** @return the file a structure has in the save of the world, or null when it is not of the world or there is no save here */
    public static Path findWorldFile(String id)
    {
        String namespace = getNamespace(id);
        String path = getPath(id);
        Path generated = getGeneratedPath();

        if (generated != null)
        {
            Path file = generated.resolve(namespace).resolve("structures").resolve(path);

            if (Files.isRegularFile(file))
            {
                return file;
            }
        }

        /* Check world: prefix through source pack */
        Link worldLink = new Link("world", (namespace.equals("minecraft") ? "" : namespace + "/") + path);
        File worldFile = BBSMod.getProvider().getFile(worldLink);

        return worldFile != null && worldFile.exists() ? worldFile.toPath() : null;
    }

    /** Whether the structure comes with Minecraft, a data pack or a mod. */
    public static boolean isBuiltIn(String id)
    {
        try (InputStream stream = VanillaStructureSource.openStream(getNamespace(id), getPath(id)))
        {
            return stream != null;
        }
        catch (Exception e)
        {
            return false;
        }
    }

    private static StructureRenderData load(String id) throws Exception
    {
        if (StructureIds.isAsset(id))
        {
            Link link = Link.assets(StructureIds.assetPath(id));

            try (InputStream stream = BBSMod.getProvider().getAsset(link))
            {
                if (stream == null)
                {
                    return null;
                }

                CompoundTag nbt = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());

                return StructureFormatParsers.parseAny(id, nbt);
            }
        }

        /* Check world structure or standard namespace */
        Path file = findWorldFile(id);

        if (file != null)
        {
            CompoundTag nbt = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());

            return StructureFormatParsers.parseAny(id, nbt);
        }

        /* Fallback to built-in Minecraft, datapack, and mod structure templates */
        try (InputStream stream = VanillaStructureSource.openStream(getNamespace(id), getPath(id)))
        {
            if (stream != null)
            {
                CompoundTag nbt = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());

                return StructureFormatParsers.parseAny(id, nbt);
            }
        }

        return null;
    }
}
