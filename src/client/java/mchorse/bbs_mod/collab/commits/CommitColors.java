package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.loader.api.FabricLoader;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.File;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/**
 * Local mirror and legacy fallback of commit colours.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CommitColors
{
    public static final int DEFAULT = Colors.GRAY;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, Integer> COLORS = new HashMap<>();

    private static boolean loaded;

    public static int get(String filmId, String commitId)
    {
        load();

        Integer color = COLORS.get(key(filmId, commitId));

        return color == null ? DEFAULT : color;
    }

    public static boolean has(String filmId, String commitId)
    {
        load();

        return COLORS.containsKey(key(filmId, commitId));
    }

    public static void set(String filmId, String commitId, int color)
    {
        load();
        COLORS.put(key(filmId, commitId), Colors.opaque(color));
        save();
    }

    private static String key(String filmId, String commitId)
    {
        return (filmId == null ? "" : filmId) + '\t' + (commitId == null ? "" : commitId);
    }

    private static File file()
    {
        return new File(FabricLoader.getInstance().getConfigDir().toFile(), "bbs_collab_commit_colors.json");
    }

    private static File legacyFile()
    {
        return new File(FabricLoader.getInstance().getConfigDir().toFile(), "bbs_together_commit_colors.json");
    }

    private static void load()
    {
        if (loaded)
        {
            return;
        }

        loaded = true;

        File file = file();

        if (!file.isFile())
        {
            file = legacyFile();
        }

        if (!file.isFile())
        {
            return;
        }

        try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8))
        {
            JsonObject root = GSON.fromJson(reader, JsonObject.class);

            if (root == null)
            {
                return;
            }

            for (Map.Entry<String, JsonElement> entry : root.entrySet())
            {
                COLORS.put(entry.getKey(), entry.getValue().getAsInt());
            }
        }
        catch (Exception ignored)
        {
            /* Fall back gracefully when config file is unreadable or corrupt. */
        }
    }

    private static void save()
    {
        JsonObject root = new JsonObject();

        for (Map.Entry<String, Integer> entry : COLORS.entrySet())
        {
            root.addProperty(entry.getKey(), entry.getValue());
        }

        try
        {
            Files.writeString(file().toPath(), GSON.toJson(root), StandardCharsets.UTF_8);
        }
        catch (Exception ignored)
        {
            /* Keep colour in memory even if config directory is read-only. */
        }
    }

    private CommitColors()
    {}
}
