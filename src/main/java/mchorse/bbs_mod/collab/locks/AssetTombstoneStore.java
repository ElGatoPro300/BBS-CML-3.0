package mchorse.bbs_mod.collab.locks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure domain store recording deleted model tombstones so stale peers do not resurrect removed models.
 */
public final class AssetTombstoneStore
{
    public static final long TOMBSTONE_TTL_MS = 30L * 24L * 60L * 60L * 1000L;
    public static final int MAX_TOMBSTONES = 10_000;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final ConcurrentHashMap<String, Long> deleted = new ConcurrentHashMap<>();
    private File file;
    private boolean dirty;

    public synchronized void load(File targetFile)
    {
        this.file = targetFile;
        this.deleted.clear();
        this.dirty = false;

        if (targetFile == null || !targetFile.isFile())
        {
            return;
        }

        try (Reader reader = Files.newBufferedReader(targetFile.toPath(), StandardCharsets.UTF_8))
        {
            JsonElement parsed = JsonParser.parseReader(reader);

            if (parsed == null || !parsed.isJsonObject())
            {
                return;
            }

            JsonObject root = parsed.getAsJsonObject();

            if (!root.has("models") || !root.get("models").isJsonObject())
            {
                return;
            }

            JsonObject models = root.getAsJsonObject("models");

            for (Map.Entry<String, JsonElement> entry : models.entrySet())
            {
                if (entry.getValue().isJsonPrimitive())
                {
                    this.deleted.put(entry.getKey(), entry.getValue().getAsLong());
                }
            }

            this.trim(System.currentTimeMillis());
        }
        catch (Exception e)
        {
            System.err.println("[BBSCollab] Failed to load asset tombstones: " + e.getMessage());
        }
    }

    public synchronized void clear()
    {
        this.deleted.clear();
        this.file = null;
        this.dirty = false;
    }

    public synchronized void markDeleted(String modelId, long now)
    {
        if (modelId == null || modelId.isEmpty())
        {
            return;
        }

        this.deleted.put(modelId, now);
        this.dirty = true;
        this.trim(now);
        this.save();
    }

    public synchronized void unmark(String modelId)
    {
        if (modelId == null || modelId.isEmpty())
        {
            return;
        }

        if (this.deleted.remove(modelId) != null)
        {
            this.dirty = true;
            this.save();
        }
    }

    public synchronized boolean isTombstoned(String modelId, long now)
    {
        if (modelId == null || modelId.isEmpty())
        {
            return false;
        }

        Long at = this.deleted.get(modelId);

        if (at == null)
        {
            return false;
        }

        if (now - at > TOMBSTONE_TTL_MS)
        {
            this.deleted.remove(modelId);
            this.dirty = true;
            this.save();

            return false;
        }

        return true;
    }

    public synchronized void save()
    {
        if (this.file == null || !this.dirty)
        {
            return;
        }

        try
        {
            Path target = this.file.toPath();

            Files.createDirectories(target.getParent());

            JsonObject root = new JsonObject();
            JsonObject models = new JsonObject();

            for (Map.Entry<String, Long> entry : this.deleted.entrySet())
            {
                models.addProperty(entry.getKey(), entry.getValue());
            }

            root.add("models", models);

            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");

            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8))
            {
                GSON.toJson(root, writer);
            }

            try
            {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            catch (AtomicMoveNotSupportedException e)
            {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }

            this.dirty = false;
        }
        catch (Exception e)
        {
            System.err.println("[BBSCollab] Failed to save asset tombstones: " + e.getMessage());
        }
    }

    private void trim(long now)
    {
        Iterator<Map.Entry<String, Long>> iterator = this.deleted.entrySet().iterator();

        while (iterator.hasNext())
        {
            Map.Entry<String, Long> entry = iterator.next();

            if (now - entry.getValue() > TOMBSTONE_TTL_MS)
            {
                iterator.remove();
                this.dirty = true;
            }
        }

        if (this.deleted.size() <= MAX_TOMBSTONES)
        {
            return;
        }

        Iterator<String> purge = this.deleted.keySet().iterator();

        while (this.deleted.size() > MAX_TOMBSTONES && purge.hasNext())
        {
            purge.next();
            purge.remove();
            this.dirty = true;
        }
    }
}
