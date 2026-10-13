package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.StructureSaver;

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
 * Discovers, loads, caches, and provides structure NBT data from both world saves
 * and BBS assets packs.
 */
public class StructureManager
{
    private static final Map<String, SoftReference<StructureRenderData>> CACHE = new HashMap<>();
    private static final Set<String> FAILED = new HashSet<>();

    private static StructureRenderData preview;

    private static final String PREVIEW_PREFIX = "bbs:preview/";
    private static final String ASSETS_PREFIX = Link.ASSETS + Link.SOURCE_SEPARATOR;
    private static final String EXTENSION = ".nbt";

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

        generation += 1;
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
        return ASSETS_PREFIX + path;
    }

    private static String toAssetId(Link link)
    {
        String path = link.path.substring(StructureSaver.ASSETS_FOLDER.length() + 1);

        return assetId(path.substring(0, path.length() - EXTENSION.length()));
    }

    public static List<String> getStructureIds()
    {
        checkServer();

        List<String> ids = new ArrayList<>();

        collectAssetIds(ids);
        collectWorldIds(ids);

        return ids;
    }

    private static void collectAssetIds(List<String> ids)
    {
        for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets(StructureSaver.ASSETS_FOLDER)))
        {
            if (link.path.endsWith(EXTENSION))
            {
                ids.add(toAssetId(link));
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
                    files.filter((p) -> p.getFileName().toString().endsWith(EXTENSION)).forEach((file) ->
                    {
                        String relative = structures.relativize(file).toString().replace('\\', '/');

                        relative = relative.substring(0, relative.length() - EXTENSION.length());
                        ids.add(namespace.getFileName() + ":" + relative);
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

    private static StructureRenderData load(String id) throws Exception
    {
        if (id.startsWith(ASSETS_PREFIX))
        {
            Link link = Link.assets(StructureSaver.ASSETS_FOLDER + "/" + id.substring(ASSETS_PREFIX.length()) + EXTENSION);

            try (InputStream stream = BBSMod.getProvider().getAsset(link))
            {
                if (stream == null)
                {
                    return null;
                }

                CompoundTag nbt = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());

                return StructureRenderData.parse(id, nbt);
            }
        }

        /* Check world structure or standard namespace */
        int colon = id.indexOf(':');
        String namespace = colon >= 0 ? id.substring(0, colon) : "minecraft";
        String path = colon >= 0 ? id.substring(colon + 1) : id;

        Path generated = getGeneratedPath();

        if (generated != null)
        {
            Path file = generated.resolve(namespace).resolve("structures").resolve(path + EXTENSION);

            if (Files.isRegularFile(file))
            {
                CompoundTag nbt = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());

                return StructureRenderData.parse(id, nbt);
            }
        }

        /* Check world: prefix through source pack */
        Link worldLink = new Link("world", (namespace.equals("minecraft") ? "" : namespace + "/") + path + EXTENSION);
        File worldFile = BBSMod.getProvider().getFile(worldLink);

        if (worldFile != null && worldFile.exists())
        {
            CompoundTag nbt = NbtIo.readCompressed(worldFile.toPath(), NbtAccounter.unlimitedHeap());

            return StructureRenderData.parse(id, nbt);
        }

        return null;
    }
}
