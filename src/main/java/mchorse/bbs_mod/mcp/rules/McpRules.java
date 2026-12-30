package mchorse.bbs_mod.mcp.rules;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * What the user writes for the programs that use BBS: a text for everything and another one for each world. They are kept
 * with the game and not in the worlds, so a world made by others cannot bring orders.
 */
public final class McpRules
{
    /** What clients are given of each text: a long one costs them context and is followed worse */
    public static final int MAX_LENGTH = 8000;

    private final Path general;
    private final Path worlds;

    public McpRules(Path general, Path worlds)
    {
        this.general = general;
        this.worlds = worlds;
    }

    /** @param world the key of a world, or null for the general rules. @return the whole text, empty when there is none */
    public String load(String world) throws IOException
    {
        Path path = this.getPath(world);

        /* People edit it with any program, so bytes that are not UTF-8 must not break it */
        return Files.isRegularFile(path) ? new String(Files.readAllBytes(path), StandardCharsets.UTF_8) : "";
    }

    public void save(String world, String text) throws IOException
    {
        Path path = this.getPath(world);

        if (text.isBlank())
        {
            Files.deleteIfExists(path);

            return;
        }

        Files.createDirectories(path.getParent());
        Files.write(path, text.getBytes(StandardCharsets.UTF_8));
    }

    private Path getPath(String world)
    {
        return world == null ? this.general : this.worlds.resolve(world + ".md");
    }

    /** @return the text as clients get it */
    public static String shorten(String text)
    {
        String clean = text.strip();

        return clean.length() <= MAX_LENGTH ? clean : clean.substring(0, MAX_LENGTH) + "\n(The rest was cut: it is too long)";
    }
}
