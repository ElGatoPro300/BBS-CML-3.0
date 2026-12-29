package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.api.client.editor.EditorCatalogApi;
import mchorse.bbs_mod.api.client.editor.FilmEditorApi;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.mcp.server.ClientThreadCall;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Objects;

/** Looks at films without changing them. */
public final class FilmReadTools
{
    private static final int DEFAULT_LIMIT = 50;

    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool("film_list", "Ids of the films of this world, with their folders.",
            McpPermission.READ, new JsonSchemaBuilder().build(), (arguments) ->
        {
            List<String> films = ClientThreadCall.await(FilmEditorApi::listFilms);

            return McpToolResult.json(CatalogTools.page(films, 0, films.size()));
        }));

        registry.register(new McpTool("film_open", "Shows a film in the film editor. It is refused while another film has unsaved changes.",
            McpPermission.READ, new JsonSchemaBuilder().string("film", "Id of the film").build(), (arguments) ->
        {
            String id = arguments.get("film").getAsString();

            ClientThreadCall.await(() -> FilmEditorApi.openFilm(id));

            return McpToolResult.text("Opened " + id);
        }));

        registry.register(new McpTool("film_read", "Reads a film by path. By default it describes the values one level below the path, with their type and data. With raw it gives the whole data of the value, in the shape that film_edit writes.",
            McpPermission.READ, new JsonSchemaBuilder().optional()
                .string("film", "Id of a saved film; the open one, with its unsaved changes, when left out")
                .strings("path", "Segments from the film to the value, such as [\"replays\", \"0\"]; the film itself when left out")
                .integer("depth", "Levels to open below the path, 1 by default", 0L, 6L)
                .integer("offset", "First child of the path", 0L, 1000000L)
                .integer("limit", "Children of each value, 50 by default", 1L, 500L)
                .bool("raw", "Give the data instead of the description").build(), FilmReadTools::read));

        registry.register(new McpTool("film_describe_replay", "Channels of a replay of the open film that can have keyframes: its own (position, rotation, items...) and the properties of its form; and the bones of its model.",
            McpPermission.READ, new JsonSchemaBuilder().integer("replay", "Index of the replay", 0L, 10000L).build(), (arguments) ->
        {
            int index = McpArguments.getInt(arguments, "replay", 0);

            return McpToolResult.json(ClientThreadCall.run(() -> describeReplay(getReplay(FilmEditorApi.copyOpenFilm(), index))));
        }));
    }

    static Replay getReplay(Film film, int index)
    {
        List<Replay> replays = film.replays.getList();

        if (index < 0 || index >= replays.size())
        {
            throw new McpToolException("There is no replay " + index + ": the film has " + replays.size());
        }

        return replays.get(index);
    }

    private static McpToolResult read(JsonObject arguments) throws InterruptedException
    {
        String id = McpArguments.getString(arguments, "film", null);
        boolean open = id == null || ClientThreadCall.run(() -> Objects.equals(id, FilmEditorApi.getOpenFilmId()));
        Film film = open ? ClientThreadCall.run(FilmEditorApi::copyOpenFilm) : ClientThreadCall.await(() -> FilmEditorApi.readFilm(id));
        List<String> path = McpArguments.getStrings(arguments, "path");

        /* Items and blocks in the data need the registries of the game */
        return McpToolResult.json(ClientThreadCall.run(() -> McpArguments.getBool(arguments, "raw", false)
            ? ValueTreeJson.read(film, path)
            : ValueTreeJson.describe(film, path, McpArguments.getInt(arguments, "depth", 1),
                McpArguments.getInt(arguments, "offset", 0), McpArguments.getInt(arguments, "limit", DEFAULT_LIMIT))));
    }

    private static JsonObject describeReplay(Replay replay)
    {
        JsonObject object = new JsonObject();
        JsonArray own = new JsonArray();
        Form form = replay.form.get();

        replay.keyframes.getAll().forEach((channel) -> own.add(channel.getId()));
        object.addProperty("name", replay.getName());
        object.add("channels", own);

        if (form != null)
        {
            object.addProperty("form", form.getFormId());
            object.add("form_channels", ValueTreeJson.toArray(EditorCatalogApi.getFormProperties(form)));
            object.add("bones", ValueTreeJson.toArray(EditorCatalogApi.getFormBones(form)));
        }

        return object;
    }

    private FilmReadTools()
    {}
}
