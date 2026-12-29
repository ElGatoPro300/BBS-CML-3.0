package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * What the Mine-imator that a project is saved in knows about Minecraft: which block of the game each of its own is... Only
 * read from where the person has it: nothing of it comes with this mod.
 */
final class MineimatorInstallation
{
    private static final String DATA = "Data/Minecraft";
    private static final String EXTENSION = ".midata";
    private static final String MODELS = "assets/minecraft/models/";
    private static final String PARTICLES = "particle/";
    /** The lists of models, with their folders. */
    private static final Map<String, String> LISTS = Map.of("characters", MODELS + "character/", "special_blocks", MODELS + "special_block/");

    /** What it says of a model, and the folder of its file. */
    record Entry(JsonObject data, String folder)
    {}

    private final JsonObject data;
    /** The files of the same version, or {@code null}. */
    private final Path archive;

    /** Looks for it from the folder of a project up, where Mine-imator saves them by default. */
    static MineimatorInstallation find(Path project)
    {
        try
        {
            Path newest = findNewest(project);
            JsonElement root = newest == null ? null : JsonParser.parseString(Files.readString(newest));

            if (root != null && root.isJsonObject())
            {
                return new MineimatorInstallation(root.getAsJsonObject(), getArchive(newest));
            }
        }
        catch (IOException | JsonParseException exception)
        {
            /* The same as if it was not there */
        }

        return new MineimatorInstallation(new JsonObject(), null);
    }

    /** The files of Minecraft of the Mine-imator that a folder is in, or {@code null}. */
    static Path findArchive(Path inside) throws IOException
    {
        Path newest = findNewest(inside);

        return newest == null ? null : getArchive(newest);
    }

    /** What it knows of the newest version of Minecraft, or {@code null}. */
    private static Path findNewest(Path inside) throws IOException
    {
        for (Path folder = inside; folder != null; folder = folder.getParent())
        {
            Path data = folder.resolve(DATA);

            if (Files.isDirectory(data))
            {
                try (Stream<Path> files = Files.list(data))
                {
                    return files.filter((file) -> file.getFileName().toString().endsWith(EXTENSION))
                        .max(Comparator.comparing(MineimatorInstallation::getVersion, Arrays::compare)).orElse(null);
                }
            }
        }

        return null;
    }

    private static Path getArchive(Path data)
    {
        String name = data.getFileName().toString();
        Path archive = data.resolveSibling(name.substring(0, name.length() - EXTENSION.length()) + ".zip");

        return Files.isRegularFile(archive) ? archive : null;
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

    private MineimatorInstallation(JsonObject data, Path archive)
    {
        this.data = data;
        this.archive = archive;
    }

    /** A file of Minecraft, or {@code null}. */
    byte[] read(String path) throws IOException
    {
        if (this.archive == null)
        {
            return null;
        }

        try (ZipFile zip = new ZipFile(this.archive.toFile()))
        {
            ZipEntry entry = zip.getEntry(path);

            if (entry == null || entry.isDirectory())
            {
                return null;
            }

            try (InputStream stream = zip.getInputStream(entry))
            {
                return stream.readAllBytes();
            }
        }
    }

    /**
     * A character or a special block, or {@code null} when it is not known.
     *
     * @param state takes what it has when the project does not say it
     */
    Entry getModel(String name, Map<String, String> state)
    {
        for (Map.Entry<String, String> list : LISTS.entrySet())
        {
            JsonObject model = this.find(list.getKey(), name);

            if (model != null)
            {
                parseState(MineimatorProjectReader.string(model, "default_state", "")).forEach(state::putIfAbsent);

                return new Entry(model, list.getValue());
            }
        }

        return null;
    }

    private JsonObject find(String list, String name)
    {
        for (JsonElement element : MineimatorProjectReader.array(this.data, list))
        {
            if (element.isJsonObject() && MineimatorProjectReader.string(element.getAsJsonObject(), "name", "").equals(name))
            {
                return element.getAsJsonObject();
            }
        }

        return null;
    }

    /** @return {@code #rrggbb} of a color, as {@code dye:red} or by itself, or {@code ""} */
    String getColor(String name)
    {
        String[] parts = name.split(":", 2);

        if (parts.length < 2)
        {
            return name.matches("#[0-9a-fA-F]{6}") ? name : "";
        }

        JsonObject swatch = this.find("swatches", parts[0]);

        for (JsonElement color : swatch == null ? new JsonArray() : MineimatorProjectReader.array(swatch, "colors"))
        {
            if (color.isJsonObject() && MineimatorProjectReader.string(color.getAsJsonObject(), "name", "").equals(parts[1]))
            {
                return MineimatorProjectReader.string(color.getAsJsonObject(), "value", "");
            }
        }

        return "";
    }

    /** The texture of a place in the list of items, or {@code ""}. */
    String getItem(int slot)
    {
        JsonArray items = MineimatorProjectReader.array(this.data, "item_textures");

        return slot >= 0 && slot < items.size() && items.get(slot).isJsonPrimitive() ? items.get(slot).getAsString() : "";
    }

    /** The textures of the frames of a particle of the game. */
    List<String> getParticle(String name)
    {
        JsonObject particle = this.find("particles", name);

        if (particle == null || !particle.has("frames") && !particle.has("textures"))
        {
            return List.of(particle == null ? PARTICLES + name : MineimatorProjectReader.string(particle, "texture", PARTICLES + name));
        }

        List<String> textures = new ArrayList<>();

        MineimatorProjectReader.array(particle, "textures").forEach((texture) -> textures.add(texture.getAsString()));

        int frames = textures.isEmpty() ? (int) MineimatorProjectReader.number(particle, "frames", 1D) : 0;

        for (int i = 0; i < frames; i++)
        {
            textures.add(MineimatorProjectReader.string(particle, "texture", PARTICLES + name) + "_" + i);
        }

        return textures;
    }

    /**
     * The id in the game of a block of Mine-imator, or {@code null} when it is not known.
     *
     * @param state takes what the block has when the project does not say it
     */
    String getBlock(String name, Map<String, String> state)
    {
        JsonObject block = this.find("blocks", name);

        if (block == null)
        {
            return null;
        }

        parseState(MineimatorProjectReader.string(block, "default_state", "")).forEach(state::putIfAbsent);

        return getId(block.get("id"), state);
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
