package mchorse.bbs_mod.audio;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.audio.SoundCatalog.Entry;
import mchorse.bbs_mod.audio.ogg.VorbisReader;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.IOUtils;
import mchorse.bbs_mod.utils.NaturalOrderComparator;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Client adapter that indexes Minecraft and resource-pack / mod sounds from {@code sounds.json},
 * decodes previews directly in memory (zero temporary disk files), tracks already-imported local
 * audio files in memory (zero per-frame disk I/O), and handles import/rename/delete operations.
 */
public final class VanillaSoundSource
{
    private static List<Entry> cachedResourceSounds;
    private static Map<String, Entry> cachedResourceById = Map.of();
    private static ResourceManager cachedResourceManager;

    private static List<Entry> cachedLocalSounds = List.of();
    private static Map<String, String> importedBaseNameToLink = Map.of();

    public static void invalidate()
    {
        cachedResourceSounds = null;
        cachedResourceById = Map.of();
        cachedResourceManager = null;
        refreshLocalCache();
    }

    public static void refreshLocalCache()
    {
        List<Entry> locals = new ArrayList<>();
        Map<String, String> imported = new HashMap<>();

        for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets("audio")))
        {
            if (!SoundCatalog.isSupportedExtension(link.path))
            {
                continue;
            }

            String full = link.toString();

            locals.add(Entry.local(full, false));

            String rel = SoundCatalog.formatLocalDisplayName(full);
            String base = SoundCatalog.stripExtension(rel).toLowerCase(Locale.ROOT);

            imported.putIfAbsent(base, full);
        }

        locals.sort((a, b) -> NaturalOrderComparator.compare(true, a.displayName(), b.displayName()));

        cachedLocalSounds = Collections.unmodifiableList(locals);
        importedBaseNameToLink = Collections.unmodifiableMap(imported);
    }

    public static List<Entry> getLocalSounds()
    {
        return cachedLocalSounds;
    }

    public static boolean localFileExists(String assetLink)
    {
        if (assetLink == null || assetLink.isEmpty())
        {
            return false;
        }

        File file = BBSMod.getProvider().getFile(Link.create(assetLink));

        return file != null && file.isFile();
    }

    public static List<Entry> getResourceSounds()
    {
        ResourceManager manager = Minecraft.getInstance().getResourceManager();

        if (cachedResourceSounds != null && cachedResourceManager == manager)
        {
            return cachedResourceSounds;
        }

        Map<String, Entry> discovered = new LinkedHashMap<>();

        if (manager != null)
        {
            for (String namespace : manager.getNamespaces())
            {
                collectNamespaceSounds(manager, namespace, discovered);
            }
        }

        List<Entry> sorted = new ArrayList<>(discovered.values());

        sorted.sort((a, b) -> NaturalOrderComparator.compare(true, a.displayName(), b.displayName()));

        cachedResourceManager = manager;
        cachedResourceSounds = Collections.unmodifiableList(sorted);
        cachedResourceById = Collections.unmodifiableMap(discovered);

        return cachedResourceSounds;
    }

    public static Entry findResourceSound(String id)
    {
        if (id == null || id.isEmpty())
        {
            return null;
        }

        if (cachedResourceSounds == null)
        {
            getResourceSounds();
        }

        return cachedResourceById.get(id);
    }

    /**
     * O(1) lookup checking whether a Minecraft / mod sound has already been imported into
     * {@code assets/audio/}. Zero disk I/O during rendering.
     */
    public static String getImportedLink(Entry entry)
    {
        if (entry == null)
        {
            return null;
        }

        if (entry.local())
        {
            return entry.id();
        }

        String nestedBase = SoundCatalog.suggestImportRelativeBase(entry).toLowerCase(Locale.ROOT);
        String existing = importedBaseNameToLink.get(nestedBase);

        if (existing != null)
        {
            return existing;
        }

        String legacyBase = SoundCatalog.suggestLegacyImportBaseName(entry).toLowerCase(Locale.ROOT);

        return importedBaseNameToLink.get(legacyBase);
    }

    /**
     * Decode a preview {@link Wave} for either a local file or a Minecraft/mod resource sound
     * directly in memory.
     */
    public static Wave loadPreviewWave(Entry entry) throws Exception
    {
        if (entry == null)
        {
            return null;
        }

        if (entry.local())
        {
            Link link = Link.create(entry.id());

            if (BBSMod.getProvider().getFile(link) == null)
            {
                return null;
            }

            return AudioReader.read(BBSMod.getProvider(), link);
        }

        ResourceManager manager = Minecraft.getInstance().getResourceManager();
        Optional<Resource> resource = resolveOggResource(manager, entry);

        if (resource.isEmpty())
        {
            return null;
        }

        try (InputStream stream = resource.get().open())
        {
            return VorbisReader.read(Link.create(entry.id()), stream);
        }
    }

    /**
     * Copy a Minecraft / mod {@code .ogg} sound into {@code assets/audio/} and return its
     * {@code assets:audio/...} {@link Link}. Returns the existing link if already imported.
     */
    public static Link importSound(Entry entry) throws IOException
    {
        if (entry == null)
        {
            return null;
        }

        if (entry.local())
        {
            return Link.create(entry.id());
        }

        String existing = getImportedLink(entry);

        if (existing != null && localFileExists(existing))
        {
            return Link.create(existing);
        }

        ResourceManager manager = Minecraft.getInstance().getResourceManager();
        Optional<Resource> resource = resolveOggResource(manager, entry);

        if (resource.isEmpty())
        {
            return null;
        }

        String subFolder = SoundCatalog.suggestImportFolder(entry);
        File targetDir = new File(BBSMod.getAudioFolder(), subFolder);

        if (!targetDir.exists())
        {
            targetDir.mkdirs();
        }

        String fileName = SoundCatalog.suggestImportFileName(entry);
        File target = new File(targetDir, fileName + ".ogg");

        if (target.exists())
        {
            int suffix = 1;

            while (target.exists() && suffix < 999)
            {
                target = new File(targetDir, fileName + "_" + suffix + ".ogg");
                suffix += 1;
            }
        }

        try (InputStream stream = resource.get().open())
        {
            Files.copy(stream, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }

        refreshLocalCache();

        return Link.assets("audio/" + subFolder + "/" + target.getName());
    }

    /**
     * Rename a local {@code assets:audio/...} file while preserving its actual extension
     * ({@code .ogg} or {@code .wav}) and subfolder path.
     */
    public static String renameLocalSound(String oldAssetLink, String requestedName)
    {
        if (oldAssetLink == null || requestedName == null)
        {
            return null;
        }

        String trimmed = requestedName.trim();

        if (trimmed.isEmpty())
        {
            return null;
        }

        Link oldLink = Link.create(oldAssetLink);
        File oldFile = BBSMod.getProvider().getFile(oldLink);

        if (oldFile == null || !oldFile.isFile())
        {
            return null;
        }

        String ext = SoundCatalog.extractExtension(oldFile.getName());
        String cleanNewBase = SoundCatalog.stripExtension(trimmed);

        if (cleanNewBase.isEmpty())
        {
            return null;
        }

        File newFile = new File(oldFile.getParentFile(), cleanNewBase + ext);

        if (newFile.exists() || newFile.equals(oldFile))
        {
            return null;
        }

        if (!oldFile.renameTo(newFile))
        {
            return null;
        }

        String oldRel = SoundCatalog.formatLocalDisplayName(oldAssetLink);
        int lastSlash = oldRel.lastIndexOf('/');
        String dirPrefix = lastSlash >= 0 ? oldRel.substring(0, lastSlash + 1) : "";
        String newAssetLink = SoundCatalog.ASSETS_AUDIO_PREFIX + dirPrefix + newFile.getName();

        refreshLocalCache();

        return newAssetLink;
    }

    /**
     * Delete a local {@code assets:audio/...} file (supports both {@code .ogg} and {@code .wav}).
     */
    public static boolean deleteLocalSound(String assetLink)
    {
        if (assetLink == null || assetLink.isEmpty())
        {
            return false;
        }

        Link link = Link.create(assetLink);
        File file = BBSMod.getProvider().getFile(link);

        if (file == null || !file.isFile() || !file.delete())
        {
            return false;
        }

        if (BBSModClient.getSounds() != null)
        {
            BBSModClient.getSounds().stop(link);
        }

        refreshLocalCache();

        return true;
    }

    private static Optional<Resource> resolveOggResource(ResourceManager manager, Entry entry)
    {
        if (manager == null || entry == null || entry.soundPath().isEmpty())
        {
            return Optional.empty();
        }

        String cleanPath = SoundCatalog.stripExtension(entry.soundPath());
        ResourceLocation resourceId = ResourceLocation.tryParse(entry.namespace() + ":sounds/" + cleanPath + ".ogg");

        return resourceId == null ? Optional.empty() : manager.getResource(resourceId);
    }

    private static void collectNamespaceSounds(ResourceManager manager, String namespace, Map<String, Entry> out)
    {
        ResourceLocation soundsJsonId = ResourceLocation.tryParse(namespace + ":sounds.json");

        if (soundsJsonId == null)
        {
            return;
        }

        List<Resource> resources = manager.getResourceStack(soundsJsonId);

        for (Resource resource : resources)
        {
            try (InputStream stream = resource.open())
            {
                String json = IOUtils.readText(stream);
                JsonElement parsed = JsonParser.parseString(json);

                if (parsed == null || !parsed.isJsonObject())
                {
                    continue;
                }

                parseSoundsJson(namespace, parsed.getAsJsonObject(), out);
            }
            catch (Exception ignored)
            {}
        }
    }

    private static void parseSoundsJson(String namespace, JsonObject root, Map<String, Entry> out)
    {
        for (Map.Entry<String, JsonElement> eventEntry : root.entrySet())
        {
            if (!eventEntry.getValue().isJsonObject())
            {
                continue;
            }

            String eventPath = eventEntry.getKey();
            JsonObject eventObj = eventEntry.getValue().getAsJsonObject();

            if (!eventObj.has("sounds") || !eventObj.get("sounds").isJsonArray())
            {
                continue;
            }

            JsonArray sounds = eventObj.getAsJsonArray("sounds");

            for (int i = 0; i < sounds.size(); i++)
            {
                JsonElement element = sounds.get(i);
                String rawRef = null;

                if (element.isJsonPrimitive())
                {
                    rawRef = element.getAsString();
                }
                else if (element.isJsonObject())
                {
                    JsonObject obj = element.getAsJsonObject();

                    if (obj.has("type") && "event".equals(obj.get("type").getAsString()))
                    {
                        continue;
                    }

                    if (obj.has("name") && obj.get("name").isJsonPrimitive())
                    {
                        rawRef = obj.get("name").getAsString();
                    }
                }

                if (rawRef == null || rawRef.isEmpty())
                {
                    continue;
                }

                int colon = rawRef.indexOf(':');
                String targetNs = colon > 0 ? rawRef.substring(0, colon) : namespace;
                String targetPath = SoundCatalog.stripExtension(colon >= 0 ? rawRef.substring(colon + 1) : rawRef);

                if (targetPath.isEmpty())
                {
                    continue;
                }

                String key = targetNs + ":" + targetPath;

                if (!out.containsKey(key))
                {
                    String category = SoundCatalog.extractCategory(targetNs, eventPath, targetPath);

                    out.put(key, Entry.resource(targetNs, targetPath, category));
                }
            }
        }
    }

    private VanillaSoundSource()
    {}
}
