package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.api.client.editor.EditorCatalogApi;
import mchorse.bbs_mod.api.client.editor.FilmEditorApi;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.mcp.server.ClientThreadCall;
import mchorse.bbs_mod.mcp.server.McpLimitsGuard;

import com.google.gson.JsonObject;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** What takes many keyframes to write by hand: poses and camera shots. Each call is one step to undo. */
public final class AnimationTools
{
    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool("film_pose", "Adds keyframes of poses to a replay of the open film, giving only the bones that change, in degrees. film_describe_replay lists the bones; look at the result with bbs_capture, since each model turns its bones its own way.",
            McpPermission.EDIT, FilmPoses.createSchema().build(), (arguments) -> McpToolResult.json(ClientThreadCall.run(() -> pose(arguments)))));

        registry.register(new McpTool("film_camera_shot", "Adds a camera shot to the open film, as a clip with keyframes that keeps the target in the middle.",
            McpPermission.EDIT, FilmShots.createSchema().build(), (arguments) -> McpToolResult.json(ClientThreadCall.run(() -> shoot(arguments)))));
    }

    private static JsonObject pose(JsonObject arguments)
    {
        McpLimitsGuard.requireOpenFilm();

        AtomicInteger count = new AtomicInteger();

        FilmEditorApi.edit((film) ->
        {
            Replay replay = FilmOperations.getReplay(film, McpArguments.getInt(arguments, "replay", 0));
            List<String> bones = replay.form.get() == null ? List.of() : EditorCatalogApi.getFormBones(replay.form.get());

            count.set(FilmPoses.apply(film, arguments, bones));
        });

        JsonObject result = new JsonObject();

        result.addProperty("poses", count.get());

        return result;
    }

    private static JsonObject shoot(JsonObject arguments)
    {
        McpLimitsGuard.requireOpenFilm();

        AtomicInteger index = new AtomicInteger();

        FilmEditorApi.edit((film) -> index.set(FilmShots.add(film, arguments)));

        JsonObject result = new JsonObject();

        result.add("clip", ValueTreeJson.toArray(List.of("camera", String.valueOf(index.get()))));

        return result;
    }

    private AnimationTools()
    {}
}
