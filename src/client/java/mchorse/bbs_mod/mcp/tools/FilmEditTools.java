package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.api.client.editor.FilmEditorApi;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.mcp.server.ClientThreadCall;
import mchorse.bbs_mod.mcp.server.McpLimitsGuard;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.function.Function;

/** Changes the open film. Every call is one step of its history, which the user can undo. */
public final class FilmEditTools
{
    private static final int MAX_PATHS = 50;

    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool("film_edit", "Changes the open film. All the operations of a call are one step to undo, and if one fails nothing changes. Operations run in order: removing a replay or a clip moves down the indices after it.",
            McpPermission.EDIT, new JsonSchemaBuilder().objects("operations", "What to do", FilmOperations.createOperationSchema()).build(),
            (arguments) -> edit((film) -> FilmOperations.apply(film, arguments.getAsJsonArray("operations")))));

        registry.register(new McpTool("film_keyframes", "Adds, changes and removes keyframes of any number of channels of the open film, as one step to undo.",
            McpPermission.EDIT, new JsonSchemaBuilder().objects("channels", "Changes of each channel", FilmOperations.createChannelSchema()).build(),
            (arguments) -> edit((film) -> FilmOperations.applyKeyframes(film, arguments.getAsJsonArray("channels")))));

        registry.register(new McpTool("film_history", "Undoes or redoes the last step of the open film, which can also be one of the user.",
            McpPermission.EDIT, new JsonSchemaBuilder().choice("action", "What to do", List.of("undo", "redo")).build(), (arguments) ->
        {
            boolean undo = arguments.get("action").getAsString().equals("undo");

            ClientThreadCall.run(() ->
            {
                McpLimitsGuard.requireOpenFilm();

                if (undo)
                {
                    FilmEditorApi.undo();
                }
                else
                {
                    FilmEditorApi.redo();
                }
            });

            return McpToolResult.text("Done");
        }));

        registry.register(new McpTool("film_save", "Saves the open film. Without it, changes are lost when the user closes it.",
            McpPermission.EDIT, new JsonSchemaBuilder().build(), (arguments) ->
        {
            ClientThreadCall.run(() ->
            {
                McpLimitsGuard.requireOpenFilm();
                FilmEditorApi.save();
            });

            return McpToolResult.text("Saved");
        }));

        registry.register(new McpTool("film_create", "Creates a film, saves it and opens it. It is refused while another film has unsaved changes.",
            McpPermission.EDIT, new JsonSchemaBuilder().string("film", "Id of the new film; / makes folders").build(), (arguments) ->
        {
            String id = arguments.get("film").getAsString();

            McpLimitsGuard.requireFilm(id);

            ClientThreadCall.await(() -> FilmEditorApi.createFilm(id));

            return McpToolResult.text("Created " + id);
        }));

        registry.register(new McpTool("film_playback", "Moves the cursor, plays or pauses, or picks a replay in the film editor.",
            McpPermission.READ, new JsonSchemaBuilder().optional()
                .integer("tick", "Where to put the cursor", 0L, 1000000L)
                .bool("playing", "Whether it plays")
                .integer("replay", "Index of the replay to pick", 0L, 100000L).build(), FilmEditTools::play));
    }

    private static McpToolResult edit(Function<Film, JsonElement> edit) throws InterruptedException
    {
        return McpToolResult.json(ClientThreadCall.run(() ->
        {
            McpLimitsGuard.requireOpenFilm();

            JsonObject result = new JsonObject();
            List<List<String>> changed = FilmEditorApi.edit((film) -> result.add("result", edit.apply(film)));
            JsonArray paths = new JsonArray();

            changed.stream().limit(MAX_PATHS).forEach((path) -> paths.add(ValueTreeJson.toArray(path)));
            result.addProperty("changed_values", changed.size());
            result.add("changed_paths", paths);

            return result;
        }));
    }

    private static McpToolResult play(JsonObject arguments) throws InterruptedException
    {
        ClientThreadCall.run(() ->
        {
            if (arguments.has("replay"))
            {
                FilmOperations.getReplay(FilmEditorApi.copyOpenFilm(), McpArguments.getInt(arguments, "replay", 0));
                FilmEditorApi.selectReplay(McpArguments.getInt(arguments, "replay", 0));
            }

            if (arguments.has("tick"))
            {
                FilmEditorApi.setTick(McpArguments.getInt(arguments, "tick", 0));
            }

            if (arguments.has("playing"))
            {
                FilmEditorApi.setPlaying(arguments.get("playing").getAsBoolean());
            }
        });

        return McpToolResult.text("Done");
    }

    private FilmEditTools()
    {}
}
