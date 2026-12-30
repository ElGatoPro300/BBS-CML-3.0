package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.api.client.editor.FilmExportApi;
import mchorse.bbs_mod.api.client.editor.FilmExportApi.Progress;
import mchorse.bbs_mod.api.client.editor.FilmExportApi.State;
import mchorse.bbs_mod.mcp.server.ClientThreadCall;

import com.google.gson.JsonObject;

import java.util.Locale;

/** Videos of the open film. A video takes longer than a call can wait, so one call starts it and others ask how it goes. */
public final class ExportTools
{
    /** From the call to the first frame of the export there is nothing to see yet */
    private static final long START_MS = 10000L;

    /* Only used on the client thread */
    private String last = "none";
    private long startTime;

    public void register(McpToolRegistry registry)
    {
        registry.register(new McpTool("export_start", "Starts recording the open film as a video, with the video settings of the user. The editor cannot be used meanwhile. Ask export_status every few seconds.",
            McpPermission.EXPORT, new JsonSchemaBuilder().build(), (arguments) ->
        {
            ClientThreadCall.run(this::start);

            return McpToolResult.text("Started");
        }));

        registry.register(new McpTool("export_status", "How the video goes, how the last one ended and the folder where they are.",
            McpPermission.READ, new JsonSchemaBuilder().build(), (arguments) -> McpToolResult.json(ClientThreadCall.run(this::describe))));

        registry.register(new McpTool("export_cancel", "Stops the video that is being recorded.",
            McpPermission.EXPORT, new JsonSchemaBuilder().build(), (arguments) ->
        {
            ClientThreadCall.run(FilmExportApi::cancel);

            return McpToolResult.text("Stopped");
        }));
    }

    private void start()
    {
        FilmExportApi.start(() -> this.last = "finished");

        this.last = "stopped before its end";
        this.startTime = System.currentTimeMillis();
    }

    private JsonObject describe()
    {
        Progress progress = FilmExportApi.getProgress();
        boolean starting = progress.state() == State.IDLE && !this.last.equals("finished") && System.currentTimeMillis() - this.startTime < START_MS;
        JsonObject status = new JsonObject();

        status.addProperty("state", starting ? "starting" : progress.state().name().toLowerCase(Locale.ROOT));

        if (progress.state() == State.RECORDING)
        {
            status.addProperty("tick", progress.tick());
            status.addProperty("start", progress.start());
            status.addProperty("end", progress.end());
        }
        else if (progress.state() == State.IDLE && !starting)
        {
            status.addProperty("last_video", this.last);
        }

        status.addProperty("folder", FilmExportApi.getFolder().getPath());

        return status;
    }
}
