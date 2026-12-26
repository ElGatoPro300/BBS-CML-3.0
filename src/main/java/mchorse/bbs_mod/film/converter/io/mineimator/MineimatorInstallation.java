package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * What the Mine-imator that a project is saved in knows about Minecraft: which block of the game each of its own is... Only
 * read from where the person has it: nothing of it comes with this mod.
 */
final class MineimatorInstallation
{
    private static final String DATA = "Data/Minecraft";
    private static final String EXTENSION = ".midata";

    private final JsonObject data;

    /** Looks for it from the folder of a project up, where Mine-imator saves them by default. */
    static MineimatorInstallation find(Path project)
    {
        for (Path folder = project; folder != null; folder = folder.getParent())
        {
            Path data = folder.resolve(DATA);

            if (Files.isDirectory(data))
            {
                return new MineimatorInstallation(read(data));
            }
        }

        return new MineimatorInstallation(new JsonObject());
    }

    /** The one of the newest version of Minecraft. */
    private static JsonObject read(Path folder)
    {
        try (Stream<Path> files = Files.list(folder))
        {
            Path newest = files.filter((file) -> file.getFileName().toString().endsWith(EXTENSION))
                .max(Comparator.comparing(MineimatorInstallation::getVersion, Arrays::compare)).orElse(null);
            JsonElement root = newest == null ? null : JsonParser.parseString(Files.readString(newest));

            return root != null && root.isJsonObject() ? root.getAsJsonObject() : new JsonObject();
        }
        catch (IOException | JsonParseException exception)
        {
            return new JsonObject();
        }
    }

    private static int[] getVersion(Path file)
    {
        String name = file.getFileName().toString();

        return Arrays.stream(name.substring(0, name.length() - EXTENSION.length()).split("[^0-9]+")).filter((part) -> !part.isEmpty() && part.length() < 9)
            .mapToInt(Integer::parseInt).toArray();
    }

    /** @return {@code a=b,c=d} as a map */
    private static Map<String, String> parseState(String state)
    {
        Map<String, String> values = new HashMap<>();

        for (String pair : state.split(","))
        {
            int equals = pair.indexOf('=');

            if (equals > 0)
            {
                values.put(pair.substring(0, equals), pair.substring(equals + 1));
            }
        }

        return values;
    }

    private MineimatorInstallation(JsonObject data)
    {
        this.data = data;
    }

    /** The texture of a place in the list of items, or {@code ""}. */
    String getItem(int slot)
    {
        JsonArray items = MineimatorProjectReader.array(this.data, "item_textures");

        return slot >= 0 && slot < items.size() && items.get(slot).isJsonPrimitive() ? items.get(slot).getAsString() : "";
    }

    /**
     * The id in the game of a block of Mine-imator, or {@code null} when it is not known.
     *
     * @param state takes what the block has when the project does not say it
     */
    String getBlock(String name, Map<String, String> state)
    {
        for (JsonElement element : MineimatorProjectReader.array(this.data, "blocks"))
        {
            if (!element.isJsonObject() || !MineimatorProjectReader.string(element.getAsJsonObject(), "name", "").equals(name))
            {
                continue;
            }

            JsonObject block = element.getAsJsonObject();

            parseState(MineimatorProjectReader.string(block, "default_state", "")).forEach(state::putIfAbsent);

            return getId(block.get("id"), state);
        }

        return null;
    }

    /** @param ids the id, or the state that each one of them is */
    private static String getId(JsonElement ids, Map<String, String> state)
    {
        if (ids == null || !ids.isJsonObject())
        {
            return ids == null || !ids.isJsonPrimitive() ? null : ids.getAsString();
        }

        String found = null;
        int most = -1;

        for (Map.Entry<String, JsonElement> entry : ids.getAsJsonObject().entrySet())
        {
            List<Map.Entry<String, String>> pairs = List.copyOf(parseState(entry.getValue().getAsString()).entrySet());

            if (pairs.size() > most && pairs.stream().allMatch((pair) -> pair.getValue().equals(state.get(pair.getKey()))))
            {
                found = entry.getKey();
                most = pairs.size();
            }
        }

        return found;
    }
}
