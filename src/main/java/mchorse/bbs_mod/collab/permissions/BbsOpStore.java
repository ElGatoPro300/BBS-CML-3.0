package mchorse.bbs_mod.collab.permissions;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Engine-agnostic permission level and domain whitelist store persisted as {@code bbsop.json}.
 *
 * <p>Levels: {@code 0} = view-only, {@code 1} = editor (restricted to domain whitelist when present),
 * {@code 2} = full admin.</p>
 */
public final class BbsOpStore
{
    public static final int LEVEL_VIEW_ONLY = 0;
    public static final int LEVEL_EDITOR = 1;
    public static final int LEVEL_ADMIN = 2;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Map<UUID, Integer> levels = new HashMap<>();
    private final Map<UUID, Set<BbsOpDomain>> grants = new HashMap<>();
    private Path storagePath;

    public static int clampLevel(int level)
    {
        return Math.max(LEVEL_VIEW_ONLY, Math.min(LEVEL_ADMIN, level));
    }

    public synchronized void load(Path path)
    {
        this.storagePath = path;
        this.levels.clear();
        this.grants.clear();

        if (path == null || !Files.isRegularFile(path))
        {
            return;
        }

        try
        {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(json);

            if (!parsed.isJsonObject())
            {
                return;
            }

            JsonObject root = parsed.getAsJsonObject();

            if (root.has("levels") && root.get("levels").isJsonObject())
            {
                this.readLevels(root.getAsJsonObject("levels"));

                if (root.has("grants") && root.get("grants").isJsonObject())
                {
                    this.readGrants(root.getAsJsonObject("grants"));
                }
            }
            else
            {
                /* Legacy flat map: { "<uuid>": 2 } */
                this.readLevels(root);
            }
        }
        catch (Exception e)
        {
            System.err.println("[BBSCollab] Failed to load bbsop store from " + path + ": " + e.getMessage());
        }
    }

    public synchronized void save()
    {
        if (this.storagePath == null)
        {
            return;
        }

        try
        {
            Path parent = this.storagePath.getParent();

            if (parent != null)
            {
                Files.createDirectories(parent);
            }

            JsonObject root = new JsonObject();
            JsonObject levelsObj = new JsonObject();

            for (Map.Entry<UUID, Integer> entry : this.levels.entrySet())
            {
                levelsObj.addProperty(entry.getKey().toString(), entry.getValue());
            }

            JsonObject grantsObj = new JsonObject();

            for (Map.Entry<UUID, Set<BbsOpDomain>> entry : this.grants.entrySet())
            {
                JsonArray array = new JsonArray();

                for (BbsOpDomain domain : entry.getValue())
                {
                    array.add(domain.id);
                }

                grantsObj.add(entry.getKey().toString(), array);
            }

            root.add("levels", levelsObj);
            root.add("grants", grantsObj);

            Path tmp = this.storagePath.resolveSibling(this.storagePath.getFileName().toString() + ".tmp");

            Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
            this.moveReplacing(tmp, this.storagePath);
        }
        catch (IOException e)
        {
            System.err.println("[BBSCollab] Failed to save bbsop store to " + this.storagePath + ": " + e.getMessage());
        }
    }

    public synchronized void reset()
    {
        this.levels.clear();
        this.grants.clear();
        this.storagePath = null;
    }

    public synchronized boolean isActive()
    {
        return this.storagePath != null;
    }

    public synchronized boolean hasExplicitEntry(UUID uuid)
    {
        return uuid != null && this.levels.containsKey(uuid);
    }

    public synchronized int getLevel(UUID uuid)
    {
        if (uuid == null)
        {
            return LEVEL_VIEW_ONLY;
        }

        return this.levels.getOrDefault(uuid, LEVEL_VIEW_ONLY);
    }

    public synchronized void setLevel(UUID uuid, int level)
    {
        if (uuid == null)
        {
            return;
        }

        this.levels.put(uuid, clampLevel(level));
        this.save();
    }

    /**
     * Returns an unmodifiable copy of the player's whitelist, or {@code null} when unrestricted.
     */
    public synchronized Set<BbsOpDomain> getWhitelist(UUID uuid)
    {
        Set<BbsOpDomain> set = this.grants.get(uuid);

        if (set == null)
        {
            return null;
        }

        EnumSet<BbsOpDomain> copy = EnumSet.noneOf(BbsOpDomain.class);

        copy.addAll(set);

        return Collections.unmodifiableSet(copy);
    }

    public synchronized boolean canEdit(UUID uuid, BbsOpDomain domain)
    {
        if (uuid == null || domain == null)
        {
            return false;
        }

        int level = this.getLevel(uuid);

        if (level <= LEVEL_VIEW_ONLY)
        {
            return false;
        }

        if (level >= LEVEL_ADMIN)
        {
            return true;
        }

        Set<BbsOpDomain> whitelist = this.grants.get(uuid);

        return whitelist == null || whitelist.contains(domain);
    }

    public synchronized void setGrant(UUID uuid, BbsOpDomain domain, boolean allow)
    {
        if (uuid == null || domain == null)
        {
            return;
        }

        Set<BbsOpDomain> existing = this.grants.get(uuid);

        if (existing == null)
        {
            existing = allow ? EnumSet.noneOf(BbsOpDomain.class) : EnumSet.allOf(BbsOpDomain.class);
            this.grants.put(uuid, existing);
        }

        if (allow)
        {
            existing.add(domain);
        }
        else
        {
            existing.remove(domain);
        }

        this.save();
    }

    public synchronized void resetGrants(UUID uuid)
    {
        if (uuid == null)
        {
            return;
        }

        this.grants.remove(uuid);
        this.save();
    }

    private void readLevels(JsonObject obj)
    {
        for (Map.Entry<String, JsonElement> entry : obj.entrySet())
        {
            try
            {
                UUID uuid = UUID.fromString(entry.getKey());
                int level = clampLevel(entry.getValue().getAsInt());

                this.levels.put(uuid, level);
            }
            catch (Exception ignored)
            {}
        }
    }

    private void readGrants(JsonObject obj)
    {
        for (Map.Entry<String, JsonElement> entry : obj.entrySet())
        {
            try
            {
                UUID uuid = UUID.fromString(entry.getKey());

                if (!entry.getValue().isJsonArray())
                {
                    continue;
                }

                EnumSet<BbsOpDomain> domains = EnumSet.noneOf(BbsOpDomain.class);

                for (JsonElement elem : entry.getValue().getAsJsonArray())
                {
                    BbsOpDomain domain = BbsOpDomain.byId(elem.getAsString());

                    if (domain != null)
                    {
                        domains.add(domain);
                    }
                }

                this.grants.put(uuid, domains);
            }
            catch (Exception ignored)
            {}
        }
    }

    private void moveReplacing(Path source, Path target) throws IOException
    {
        try
        {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }
        catch (AtomicMoveNotSupportedException e)
        {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
