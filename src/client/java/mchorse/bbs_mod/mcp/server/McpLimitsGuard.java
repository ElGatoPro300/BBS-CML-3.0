package mchorse.bbs_mod.mcp.server;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.client.editor.FilmEditorApi;
import mchorse.bbs_mod.mcp.rules.McpLimits;
import mchorse.bbs_mod.mcp.tools.McpToolException;
import mchorse.bbs_mod.mcp.tools.ValueTreeJson;

import com.google.gson.JsonObject;

/** Refuses what the limits of the settings do not let a program do. */
public final class McpLimitsGuard
{
    public static McpLimits getLimits()
    {
        return McpLimits.parse(BBSSettings.mcpProtectedFilms.get(), BBSSettings.mcpAssetFolders.get(), BBSSettings.mcpCommands.get());
    }

    /** On the client thread, in the same call as the change: the user could open another film in between */
    public static void requireOpenFilm()
    {
        String film = FilmEditorApi.getOpenFilmId();

        if (film != null)
        {
            requireFilm(film);
        }
    }

    public static void requireFilm(String film)
    {
        if (getLimits().isProtected(film))
        {
            throw new McpToolException("The user protects the film " + film + ": it can be read, but not changed");
        }
    }

    public static void requireFile(String path)
    {
        McpLimits limits = getLimits();

        if (!limits.allowsFile(path))
        {
            throw new McpToolException("The user only lets files change in these folders of the assets: " + String.join(", ", limits.folders()));
        }
    }

    public static void requireCommand(String command)
    {
        McpLimits limits = getLimits();

        if (!limits.allowsCommand(command))
        {
            throw new McpToolException("The user only lets these commands run: " + String.join(", ", limits.commands()));
        }
    }

    /** @return the limits for a client, so that it does not have to find them by trying, or null when there are none */
    public static JsonObject describe()
    {
        McpLimits limits = getLimits();

        if (limits.isEmpty())
        {
            return null;
        }

        JsonObject object = new JsonObject();

        if (!limits.films().isEmpty())
        {
            object.add("protected_films", ValueTreeJson.toArray(limits.films()));
        }

        if (!limits.folders().isEmpty())
        {
            object.add("only_asset_folders", ValueTreeJson.toArray(limits.folders()));
        }

        if (!limits.commands().isEmpty())
        {
            object.add("only_commands", ValueTreeJson.toArray(limits.commands()));
        }

        return object;
    }

    private McpLimitsGuard()
    {}
}
