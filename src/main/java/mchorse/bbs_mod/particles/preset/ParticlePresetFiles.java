package mchorse.bbs_mod.particles.preset;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Reads the JSON files of particle presets and writes them. A file that is not a preset is skipped with a message that says why, and the
 * others are read: a preset of a user that is wrong never stops the rest. Pure Java.
 */
public final class ParticlePresetFiles
{
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().create();

    /**
     * What a folder holds.
     *
     * @param presets by id, the path of the file from the folder without the extension, with {@code /}; in the order of the ids
     * @param problems one message for each file that was not read
     */
    public record Loaded(Map<String, ParticlePreset> presets, List<String> problems)
    {}

    private ParticlePresetFiles()
    {}

    /** @return the preset a text holds, or the reason it is not one */
    public static DataResult<ParticlePreset> parse(Reader reader)
    {
        try
        {
            JsonElement json = JsonParser.parseReader(reader);

            return ParticlePresetCodecs.PRESET.parse(JsonOps.INSTANCE, json);
        }
        catch (RuntimeException exception)
        {
            return DataResult.error(() -> "Not JSON: " + exception.getMessage());
        }
    }

    /**
     * Reads a preset of a file whole or not at all. A codec that is lenient about a field that may be left out gives back a preset with the
     * default in place of a value that is wrong, with the error next to it; a file that says something wrong is not taken as one that left
     * it out, so the preset is refused and the message goes to {@code problems}.
     */
    public static Optional<ParticlePreset> read(Reader reader, String id, List<String> problems)
    {
        DataResult<ParticlePreset> result = parse(reader);

        result.error().ifPresent((error) -> problems.add(id + ": " + error.message()));

        return result.result();
    }

    public static DataResult<ParticlePreset> parse(String text)
    {
        return parse(new StringReader(text));
    }

    /** @return the text of a preset, written as the game writes its own JSON files, in the order of its fields */
    public static String write(ParticlePreset preset)
    {
        return PRETTY.toJson(ParticlePresetCodecs.PRESET.encodeStart(JsonOps.INSTANCE, preset).getOrThrow(false, (message) ->
        {
            throw new IllegalStateException(message);
        })) + "\n";
    }

    /** @return the id of a file under a folder: its path without the extension, in lower case, with {@code /} */
    public static String idOf(Path folder, Path file)
    {
        String path = folder.relativize(file).toString().replace('\\', '/');

        return path.substring(0, path.length() - ".json".length()).toLowerCase(Locale.ROOT);
    }

    /** Reads every {@code .json} under a folder, also in the folders inside it; a folder that is not there holds nothing. */
    public static Loaded readFolder(Path folder)
    {
        Map<String, ParticlePreset> presets = new TreeMap<>();
        List<String> problems = new ArrayList<>();

        if (!Files.isDirectory(folder))
        {
            return new Loaded(presets, problems);
        }

        try (Stream<Path> files = Files.walk(folder))
        {
            files.filter((file) -> Files.isRegularFile(file) && file.getFileName().toString().endsWith(".json")).sorted().forEach((file) ->
            {
                String id = idOf(folder, file);

                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8))
                {
                    read(reader, id, problems).ifPresent((preset) -> presets.put(id, preset));
                }
                catch (IOException exception)
                {
                    problems.add(id + ": " + exception.getMessage());
                }
            });
        }
        catch (IOException exception)
        {
            problems.add(folder + ": " + exception.getMessage());
        }

        return new Loaded(presets, problems);
    }

    /** Writes a preset as a file of the folder, under an id (which may have folders in it). */
    public static void save(Path folder, String id, ParticlePreset preset) throws IOException
    {
        Path file = folder.resolve(id + ".json").normalize();

        if (!file.startsWith(folder.normalize()))
        {
            throw new IOException("The id leaves the folder: " + id);
        }

        Files.createDirectories(file.getParent());

        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8))
        {
            writer.write(write(preset));
        }
    }
}
