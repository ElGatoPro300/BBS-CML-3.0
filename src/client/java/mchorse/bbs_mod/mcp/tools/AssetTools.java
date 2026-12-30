package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.client.editor.FilmEditorApi;
import mchorse.bbs_mod.mcp.server.ClientThreadCall;
import mchorse.bbs_mod.mcp.server.McpLimitsGuard;
import mchorse.bbs_mod.utils.StringUtils;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Locale;

/** Files of the assets folder, and the films as files. Everything that changes them is confirmed by the user. */
public final class AssetTools
{
    private static final int DEFAULT_LENGTH = 20000;

    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool("asset_read", "Reads a file of the assets folder: a text, or a PNG picture. bbs_catalog lists them.",
            McpPermission.READ, new JsonSchemaBuilder().string("path", "Path in the assets folder, such as textures/hero.png")
                .optional()
                .integer("offset", "First character of a text", 0L, AssetFolder.MAX_READ)
                .integer("length", "Characters of a text, 20000 by default", 1L, ValueTreeJson.MAX_LENGTH).build(), AssetTools::read));

        registerConfirmed(registry, "asset_write", "Writes a file of the assets folder, new or not. The user accepts it in the game, and a replaced file is kept apart.",
            createPath().optional().string("text", "Content of a text file").string("base64", "Content of any other file"), (arguments) ->
        {
            checkPath(arguments);
            getContent(arguments);
        }, (arguments) ->
        {
            createFolder().write(getPath(arguments), getContent(arguments));

            return McpToolResult.text("Written");
        });

        registerConfirmed(registry, "asset_import", "Copies a file of the computer into the assets folder. The user accepts it in the game, and a replaced file is kept apart.",
            createPath().string("source", "Full path of the file, with the same extension"), AssetTools::checkPath, (arguments) ->
        {
            createFolder().copyFrom(arguments.get("source").getAsString(), getPath(arguments));

            return McpToolResult.text("Imported");
        });

        registerConfirmed(registry, "asset_remove", "Takes a file out of the assets folder, once the user accepts it in the game. The file is kept apart.", createPath(), (arguments) ->
        {
            checkPath(arguments);
            createFolder().requireFile(getPath(arguments));
        }, (arguments) ->
        {
            createFolder().remove(getPath(arguments));

            return McpToolResult.text("Removed");
        });

        registerConfirmed(registry, "film_rename", "Renames a film or moves it to another folder, once the user accepts it in the game.",
            new JsonSchemaBuilder().string("film", "Id of the film").string("to", "New id; / makes folders"), (arguments) ->
        {
            McpLimitsGuard.requireFilm(arguments.get("film").getAsString());
            McpLimitsGuard.requireFilm(arguments.get("to").getAsString());
        }, (arguments) ->
        {
            ClientThreadCall.await(() -> FilmEditorApi.renameFilm(arguments.get("film").getAsString(), arguments.get("to").getAsString()));

            return McpToolResult.text("Renamed");
        });

        registerConfirmed(registry, "film_delete", "Deletes a film, once the user accepts it in the game.", new JsonSchemaBuilder().string("film", "Id of the film"), (arguments) -> McpLimitsGuard.requireFilm(arguments.get("film").getAsString()), (arguments) ->
        {
            ClientThreadCall.await(() -> FilmEditorApi.deleteFilm(arguments.get("film").getAsString()));

            return McpToolResult.text("Deleted");
        });
    }

    /** @param check refuses what could not be done anyway, so that the user is not asked about it */
    private static void registerConfirmed(McpToolRegistry registry, String name, String description, JsonSchemaBuilder schema, Check check, McpTool.Handler handler)
    {
        registry.register(new McpTool(name, description, McpPermission.FILES, schema.build(), (arguments) ->
        {
            try
            {
                check.run(arguments);
            }
            catch (IOException exception)
            {
                throw new McpToolException("The path cannot be used: " + exception.getMessage(), exception);
            }

            return true;
        }, handler));
    }

    private static JsonSchemaBuilder createPath()
    {
        return new JsonSchemaBuilder().string("path", "Path in the assets folder, such as textures/hero.png");
    }

    private static AssetFolder createFolder()
    {
        return new AssetFolder(BBSMod.getAssetsFolder().toPath(), () ->
        {
            Path removed = BBSMod.getLocalPath("mcp_removed").toPath();

            return removed.resolve(StringUtils.createTimestampFilename());
        });
    }

    /** The limits are looked at after the path, which can no longer lead to another folder */
    private static void checkPath(JsonObject arguments) throws IOException
    {
        createFolder().check(getPath(arguments));
        McpLimitsGuard.requireFile(getPath(arguments));
    }

    private static String getPath(JsonObject arguments)
    {
        return arguments.get("path").getAsString();
    }

    private static McpToolResult read(JsonObject arguments) throws Exception
    {
        String path = getPath(arguments);

        if (path.toLowerCase(Locale.ROOT).endsWith(".png"))
        {
            return McpToolResult.png(createFolder().read(path));
        }

        if (!AssetFolder.isText(path))
        {
            throw new McpToolException("Only texts and PNG pictures can be read");
        }

        String text = createFolder().readText(path);
        int start = Math.min(McpArguments.getInt(arguments, "offset", 0), text.length());
        int end = Math.min(start + McpArguments.getInt(arguments, "length", DEFAULT_LENGTH), text.length());
        McpToolResult result = McpToolResult.text(text.substring(start, end));

        return start == 0 && end == text.length() ? result : result.addText("Characters " + start + " to " + end + " of " + text.length());
    }

    private static byte[] getContent(JsonObject arguments)
    {
        if (arguments.has("text") == arguments.has("base64"))
        {
            throw new McpToolException("Either text or base64 is required");
        }

        return arguments.has("text") ? arguments.get("text").getAsString().getBytes(StandardCharsets.UTF_8)
            : Base64.getDecoder().decode(arguments.get("base64").getAsString());
    }

    private AssetTools()
    {}

    @FunctionalInterface
    private interface Check
    {
        void run(JsonObject arguments) throws IOException;
    }
}
