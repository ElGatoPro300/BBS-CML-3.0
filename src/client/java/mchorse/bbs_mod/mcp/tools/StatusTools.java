package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.api.client.editor.FilmEditorApi;
import mchorse.bbs_mod.api.client.editor.ViewportCaptureApi;
import mchorse.bbs_mod.mcp.security.McpAccess;
import mchorse.bbs_mod.mcp.server.ClientThreadCall;
import mchorse.bbs_mod.mcp.server.FrameWaiter;
import mchorse.bbs_mod.mcp.server.McpLimitsGuard;
import mchorse.bbs_mod.mcp.server.McpRulesFiles;

import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.function.Supplier;

/** What BBS is showing now. */
public final class StatusTools
{
    /** The first frame can still show what was there before, and effects of shaders need another one */
    private static final int SETTLE_FRAMES = 3;

    private static final int DEFAULT_SIZE = 768;

    public static void register(McpToolRegistry registry, Supplier<McpAccess> access, FrameWaiter frames)
    {
        registry.register(new McpTool("bbs_status", "What is open in BBS right now: world, film, cursor, selected replay, unsaved changes and the permissions the user gave.",
            McpPermission.READ, new JsonSchemaBuilder().build(), (arguments) -> McpToolResult.json(ClientThreadCall.run(() -> createStatus(access.get())))));

        registry.register(new McpTool("bbs_capture", "Picture of the film viewport, without the interface. The film editor must be on screen. With a tick, the cursor moves there first.",
            McpPermission.READ, new JsonSchemaBuilder().optional()
                .integer("tick", "Tick of the film to look at", 0L, 1000000L)
                .integer("size", "Longest side in pixels, 768 by default", 64L, 2048L).build(), (arguments) -> capture(arguments, frames)));
    }

    private static McpToolResult capture(JsonObject arguments, FrameWaiter frames) throws InterruptedException
    {
        if (arguments.has("tick"))
        {
            int tick = McpArguments.getInt(arguments, "tick", 0);

            ClientThreadCall.run(() -> FilmEditorApi.setTick(tick));
        }

        frames.await(SETTLE_FRAMES);

        int size = McpArguments.getInt(arguments, "size", DEFAULT_SIZE);

        return McpToolResult.png(ClientThreadCall.await(() -> ViewportCaptureApi.capture(size)));
    }

    private static JsonObject createStatus(McpAccess access)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        JsonObject status = new JsonObject();
        JsonArray permissions = new JsonArray();
        String film = FilmEditorApi.getOpenFilmId();

        for (McpPermission permission : McpPermission.values())
        {
            if (access.allows(permission))
            {
                permissions.add(permission.id);
            }
        }

        status.addProperty("minecraft", SharedConstants.getGameVersion().getName());
        status.addProperty("world_open", client.world != null);
        status.addProperty("single_player", client.isInSingleplayer());
        status.add("permissions", permissions);
        status.addProperty("film_editor_on_screen", FilmEditorApi.isShowing());

        if (film != null)
        {
            JsonObject open = new JsonObject();

            open.addProperty("id", film);
            open.addProperty("unsaved_changes", FilmEditorApi.hasUnsavedChanges());
            open.addProperty("can_edit", FilmEditorApi.canEdit());
            open.addProperty("tick", FilmEditorApi.getTick());
            open.addProperty("playing", FilmEditorApi.isPlaying());
            open.addProperty("selected_replay", FilmEditorApi.getSelectedReplay());
            status.add("film", open);
        }

        JsonObject limits = McpLimitsGuard.describe();
        JsonObject rules = McpRulesFiles.describe();

        if (limits != null)
        {
            status.add("limits", limits);
        }

        if (rules != null)
        {
            status.add("rules", rules);
        }

        return status;
    }

    private StatusTools()
    {}
}
