package mchorse.bbs_mod.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Per-option overrides and optimistic merging, including unknown keys from older ports. */
public final class PreferenceStore
{
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path shared;
    private final Path local;
    private JsonObject overrides = new JsonObject();
    private JsonObject baseline = new JsonObject();
    private JsonObject inherited = new JsonObject();
    private JsonObject original = new JsonObject();
    private JsonObject defaults;

    public PreferenceStore(Path shared, Path local)
    {
        this.shared = shared;
        this.local = local;
    }

    public synchronized String load(String defaults) throws IOException
    {
        if (this.defaults == null)
        {
            this.defaults = JsonParser.parseString(defaults).getAsJsonObject();
        }
        this.original = read(this.shared);
        this.inherited = this.defaults.deepCopy();
        overlay(this.inherited, this.original);
        this.overrides = read(this.local);
        this.baseline = this.inherited.deepCopy();
        overlay(this.baseline, this.overrides);

        return this.baseline.toString();
    }

    public synchronized boolean isLocal(String category, String key)
    {
        return get(this.overrides, category, key) != null;
    }

    public synchronized String setLocal(String category, String key, boolean local, String current) throws IOException
    {
        JsonObject values = JsonParser.parseString(current).getAsJsonObject();
        JsonObject next = this.overrides.deepCopy();

        if (local)
        {
            put(next, category, key, get(values, category, key));
        }
        else if (next.has(category))
        {
            next.getAsJsonObject(category).remove(key);

            if (next.getAsJsonObject(category).size() == 0)
            {
                next.remove(category);
            }
        }

        AtomicFiles.locked(this.local, () ->
        {
            AtomicFiles.replace(this.local, format(next).getBytes(StandardCharsets.UTF_8));
            return null;
        });
        this.overrides = next;
        this.inherited = read(this.shared);

        if (!local)
        {
            JsonElement value = get(this.inherited, category, key);
            JsonElement actual = value;

            if (value == null)
            {
                value = get(this.defaults, category, key);
            }

            put(values, category, key, value);
            if (actual != null)
            {
                put(this.original, category, key, actual);
            }
            else if (this.original.has(category))
            {
                this.original.getAsJsonObject(category).remove(key);
            }
        }

        /* Scope changes do not publish unrelated pending edits or reset their baseline. */
        put(this.baseline, category, key, get(values, category, key));

        return values.toString();
    }

    public synchronized void save(String json) throws IOException
    {
        JsonObject values = JsonParser.parseString(json).getAsJsonObject();
        JsonObject nextOverrides = this.overrides.deepCopy();
        AtomicFiles.locked(this.shared, () ->
        {
            JsonObject disk = read(this.shared);
            JsonObject before = disk.deepCopy();

            for (String category : values.keySet())
            {
                JsonObject group = values.getAsJsonObject(category);

                for (String key : group.keySet())
                {
                    JsonElement value = group.get(key);

                    if (this.isLocal(category, key))
                    {
                        put(nextOverrides, category, key, value);
                        continue;
                    }

                    JsonElement previous = get(this.baseline, category, key);

                    if (Objects.equals(value, previous))
                    {
                        continue;
                    }

                    JsonElement actual = get(disk, category, key);
                    JsonElement original = get(this.original, category, key);

                    if (!Objects.equals(actual, original) && !Objects.equals(actual, value))
                    {
                        throw new IOException("bbs.storage.conflict: " + this.shared + "#" + category + "." + key);
                    }

                    put(disk, category, key, value);
                }
            }

            if (!disk.equals(before))
            {
                AtomicFiles.replace(this.shared, format(disk).getBytes(StandardCharsets.UTF_8));
            }
            return null;
        });

        if (nextOverrides.size() > 0 || Files.exists(this.local))
        {
            AtomicFiles.locked(this.local, () ->
            {
                AtomicFiles.replace(this.local, format(nextOverrides).getBytes(StandardCharsets.UTF_8));
                return null;
            });
        }

        this.overrides = nextOverrides;
        for (String category : values.keySet())
        {
            for (String key : values.getAsJsonObject(category).keySet())
            {
                JsonElement value = get(values, category, key);

                if (!this.isLocal(category, key) && !Objects.equals(value, get(this.baseline, category, key)))
                {
                    put(this.original, category, key, value);
                }
            }
        }
        this.baseline = values.deepCopy();
    }

    private static JsonObject read(Path file) throws IOException
    {
        if (!Files.exists(file))
        {
            return new JsonObject();
        }

        try
        {
            JsonObject data = JsonParser.parseString(Files.readString(file)).getAsJsonObject();

            for (JsonElement group : data.asMap().values())
            {
                if (!group.isJsonObject())
                {
                    throw new IOException("bbs.storage.invalid_preferences: " + file);
                }
            }

            return data;
        }
        catch (RuntimeException exception)
        {
            throw new IOException("bbs.storage.invalid_preferences: " + file, exception);
        }
    }

    private static JsonElement get(JsonObject object, String category, String key)
    {
        return object.has(category) ? object.getAsJsonObject(category).get(key) : null;
    }

    private static void put(JsonObject object, String category, String key, JsonElement value)
    {
        if (value == null)
        {
            return;
        }

        if (!object.has(category))
        {
            object.add(category, new JsonObject());
        }

        object.getAsJsonObject(category).add(key, value.deepCopy());
    }

    private static void overlay(JsonObject target, JsonObject source)
    {
        for (String category : source.keySet())
        {
            for (String key : source.getAsJsonObject(category).keySet())
            {
                put(target, category, key, get(source, category, key));
            }
        }
    }

    private static String format(JsonObject object)
    {
        return GSON.toJson(sort(object)) + "\n";
    }

    private static JsonObject sort(JsonObject source)
    {
        JsonObject sorted = new JsonObject();
        List<String> categories = new ArrayList<>(source.keySet());

        Collections.sort(categories);

        for (String category : categories)
        {
            JsonElement element = source.get(category);

            if (element != null && element.isJsonObject())
            {
                JsonObject group = element.getAsJsonObject();
                JsonObject sortedGroup = new JsonObject();
                List<String> keys = new ArrayList<>(group.keySet());

                Collections.sort(keys);

                for (String key : keys)
                {
                    sortedGroup.add(key, group.get(key));
                }

                sorted.add(category, sortedGroup);
            }
            else if (element != null)
            {
                sorted.add(category, element);
            }
        }

        return sorted;
    }
}
