package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.api.client.editor.ModelBlockEditorApi;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.mcp.server.ClientThreadCall;

import net.minecraft.util.math.BlockPos;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;

/** The model blocks around the player. */
public final class ModelBlockTools
{
    private static final int MAX_COORDINATE = 30000000;

    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool("model_block_list", "Positions of the model blocks that are loaded around the player, with the type of their form.",
            McpPermission.READ, new JsonSchemaBuilder().build(), (arguments) -> McpToolResult.json(ClientThreadCall.run(ModelBlockTools::list))));

        registry.register(new McpTool("model_block_read", "Properties of a model block: its form, its transform and its options.",
            McpPermission.READ, createPosition().build(), (arguments) ->
                McpToolResult.json(ValueTreeJson.limit(ClientThreadCall.run(() -> DataJson.toJson(ModelBlockEditorApi.read(getPos(arguments)))).getAsJsonObject()))));

        registry.register(new McpTool("model_block_edit", "Changes a model block and saves it, as one step to undo. It brings the editor of model blocks to the screen.",
            McpPermission.EDIT, createPosition().data("data", DataPatch.DESCRIPTION).build(), (arguments) ->
                McpToolResult.text(ClientThreadCall.run(() -> edit(getPos(arguments), arguments)))));

        registry.register(new McpTool("model_block_history", "Undoes or redoes the last change of the model block that is picked in the editor.",
            McpPermission.EDIT, new JsonSchemaBuilder().choice("action", "What to do", List.of("undo", "redo")).build(), (arguments) ->
        {
            ClientThreadCall.run(arguments.get("action").getAsString().equals("undo") ? ModelBlockEditorApi::undo : ModelBlockEditorApi::redo);

            return McpToolResult.text("Done");
        }));
    }

    private static JsonSchemaBuilder createPosition()
    {
        return new JsonSchemaBuilder()
            .integer("x", "Position of the block", -MAX_COORDINATE, MAX_COORDINATE)
            .integer("y", "Position of the block", -10000, 10000)
            .integer("z", "Position of the block", -MAX_COORDINATE, MAX_COORDINATE);
    }

    private static BlockPos getPos(JsonObject arguments)
    {
        return new BlockPos(McpArguments.getInt(arguments, "x", 0), McpArguments.getInt(arguments, "y", 0), McpArguments.getInt(arguments, "z", 0));
    }

    private static JsonArray list()
    {
        JsonArray blocks = new JsonArray();

        for (BlockPos pos : ModelBlockEditorApi.list())
        {
            JsonObject block = new JsonObject();
            MapType data = ModelBlockEditorApi.read(pos);

            block.addProperty("x", pos.getX());
            block.addProperty("y", pos.getY());
            block.addProperty("z", pos.getZ());
            block.addProperty("can_edit", ModelBlockEditorApi.canEdit(pos));

            if (data.get("form") instanceof MapType form)
            {
                block.addProperty("form", form.getString("id"));
            }

            blocks.add(block);
        }

        return blocks;
    }

    private static String edit(BlockPos pos, JsonObject arguments)
    {
        JsonObject patch = McpArguments.getObject(arguments, "data");

        ModelBlockEditorApi.write(pos, DataPatch.apply(ModelBlockEditorApi.read(pos), patch));

        return DataPatch.isApplied(DataJson.toJson(ModelBlockEditorApi.read(pos)), patch) ? "Done"
            : "Done, but some of the data was not taken as it was given: read the block to see what it has now";
    }

    private ModelBlockTools()
    {}
}
