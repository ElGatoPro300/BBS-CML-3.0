package mchorse.bbs_mod.mcp.rules;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * What the user does not let any program do, whatever its permissions are. Unlike the rules, BBS makes these hold.
 *
 * @param films films, or folders of films, that cannot change
 * @param folders the only folders of the assets where files can change; anywhere when empty
 * @param commands the only commands that can run, with their first words if there are more; any when empty
 */
public record McpLimits(List<String> films, List<String> folders, List<String> commands)
{
    private static final String NAMESPACE = "minecraft:";

    /** Each text is a list separated by commas, as the user writes it in the settings. */
    public static McpLimits parse(String films, String folders, String commands)
    {
        return new McpLimits(
            split(films).map(McpLimits::cleanPath).filter((path) -> !path.isEmpty()).toList(),
            split(folders).map(McpLimits::cleanPath).toList(),
            split(commands).map(McpLimits::cleanCommand).toList()
        );
    }

    private static Stream<String> split(String text)
    {
        return Arrays.stream(text.split(",")).map(String::strip).filter((entry) -> !entry.isEmpty());
    }

    private static String cleanPath(String path)
    {
        String clean = path.replace('\\', '/').strip();

        clean = clean.startsWith("assets:") ? clean.substring("assets:".length()) : clean;

        return clean.replaceAll("^/+|/+$", "");
    }

    private static String cleanCommand(String command)
    {
        String clean = command.strip().replaceAll("\\s+", " ");

        clean = clean.startsWith("/") ? clean.substring(1).strip() : clean;

        return clean.startsWith(NAMESPACE) ? clean.substring(NAMESPACE.length()) : clean;
    }

    public boolean isEmpty()
    {
        return this.films.isEmpty() && this.folders.isEmpty() && this.commands.isEmpty();
    }

    /** Whatever the case is, since many disks take both names as the same file */
    public boolean isProtected(String film)
    {
        String id = cleanPath(film).toLowerCase(Locale.ROOT);

        return this.films.stream().map((entry) -> entry.toLowerCase(Locale.ROOT))
            .anyMatch((entry) -> id.equals(entry) || id.startsWith(entry + "/"));
    }

    /** @param path a path of the assets folder that was already checked, so it has no way out of its folder */
    public boolean allowsFile(String path)
    {
        String clean = cleanPath(path);

        return this.folders.isEmpty() || this.folders.stream().anyMatch((folder) -> clean.startsWith(folder + "/"));
    }

    /** "time set" lets "time set day" run, but neither "time" nor "time settle" */
    public boolean allowsCommand(String command)
    {
        String clean = cleanCommand(command);

        return this.commands.isEmpty() || this.commands.stream().anyMatch((entry) -> clean.equals(entry) || clean.startsWith(entry + " "));
    }
}
