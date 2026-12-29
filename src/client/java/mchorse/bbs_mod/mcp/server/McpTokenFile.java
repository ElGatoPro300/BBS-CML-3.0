package mchorse.bbs_mod.mcp.server;

import mchorse.bbs_mod.mcp.security.McpToken;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Keeps the token of this game apart from the settings, which people share and which several games can have in common. */
final class McpTokenFile
{
    private final Path path;

    McpTokenFile(Path path)
    {
        this.path = path;
    }

    /** @return the saved token, or a new one when there is none */
    McpToken load() throws IOException
    {
        McpToken token = Files.isRegularFile(this.path) ? McpToken.parse(Files.readString(this.path)) : null;

        return token == null ? this.regenerate() : token;
    }

    /** Not through the files of the library: those leave a copy of what was there, and the old token has to go */
    McpToken regenerate() throws IOException
    {
        McpToken token = McpToken.generate();

        Files.createDirectories(this.path.getParent());
        Files.write(this.path, token.reveal().getBytes(StandardCharsets.UTF_8));

        return token;
    }
}
