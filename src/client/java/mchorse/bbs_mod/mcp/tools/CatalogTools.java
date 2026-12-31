package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.api.client.editor.EditorCatalogApi;
import mchorse.bbs_mod.api.client.editor.ModelDescription;
import mchorse.bbs_mod.mcp.server.ClientThreadCall;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Locale;

/** What is installed: the ids that the other tools take. */
public final class CatalogTools
{
    private static final int DEFAULT_LIMIT = 200;
    private static final int MODEL_TRIES = 50;
    private static final long MODEL_WAIT_MS = 100L;

    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool("bbs_catalog", "Ids that films can use: forms, clips, keyframe types, interpolations, models, or the files of an assets folder.",
            McpPermission.READ, new JsonSchemaBuilder()
                .choice("kind", "What to list", List.of("forms", "camera_clips", "action_clips", "keyframe_types", "interpolations", "models", "assets"))
                .optional()
                .string("folder", "Only for assets: the folder, such as textures or audio")
                .string("search", "Only ids that contain this text")
                .integer("offset", "First result", 0L, 1000000L)
                .integer("limit", "How many results, 200 by default", 1L, 1000L).build(), CatalogTools::list));

        registry.register(new McpTool("bbs_describe_model", "Bones with their parents, shape keys and animations of a model.",
            McpPermission.READ, new JsonSchemaBuilder().string("model", "Id of the model").build(), CatalogTools::describeModel));
    }

    private static McpToolResult list(JsonObject arguments) throws InterruptedException
    {
        String search = McpArguments.getString(arguments, "search", "").toLowerCase(Locale.ROOT);
        List<String> ids = ClientThreadCall.run(() -> read(arguments)).stream()
            .filter((id) -> id.toLowerCase(Locale.ROOT).contains(search)).toList();

        return McpToolResult.json(page(ids, McpArguments.getInt(arguments, "offset", 0), McpArguments.getInt(arguments, "limit", DEFAULT_LIMIT)));
    }

    private static List<String> read(JsonObject arguments)
    {
        return switch (arguments.get("kind").getAsString())
        {
            case "forms" -> EditorCatalogApi.getFormTypes();
            case "camera_clips" -> EditorCatalogApi.getCameraClipTypes();
            case "action_clips" -> EditorCatalogApi.getActionClipTypes();
            case "keyframe_types" -> EditorCatalogApi.getKeyframeTypes();
            case "interpolations" -> EditorCatalogApi.getInterpolations();
            case "models" -> EditorCatalogApi.getModels();
            default -> EditorCatalogApi.listAssets(McpArguments.getString(arguments, "folder", ""));
        };
    }

    static JsonObject page(List<String> ids, int offset, int limit)
    {
        JsonObject page = new JsonObject();
        int start = Math.min(offset, ids.size());

        page.addProperty("count", ids.size());
        page.add("ids", ValueTreeJson.toArray(ids.subList(start, Math.min(ids.size(), start + limit))));

        return page;
    }

    private static McpToolResult describeModel(JsonObject arguments) throws InterruptedException
    {
        String id = arguments.get("model").getAsString();

        for (int i = 0; i < MODEL_TRIES; i++)
        {
            ModelDescription model = ClientThreadCall.run(() -> EditorCatalogApi.describeModel(id));

            if (model != null)
            {
                return McpToolResult.json(toJson(model));
            }

            if (!ClientThreadCall.run(() -> EditorCatalogApi.isModelPending(id)))
            {
                throw new McpToolException("There is no model " + id + ", or it could not be loaded");
            }

            Thread.sleep(MODEL_WAIT_MS);
        }

        throw new McpToolException("The model " + id + " is still loading: try again");
    }

    private static JsonObject toJson(ModelDescription model)
    {
        JsonObject object = new JsonObject();
        JsonArray bones = new JsonArray();

        for (ModelDescription.Bone bone : model.bones())
        {
            JsonObject entry = new JsonObject();

            entry.addProperty("name", bone.name());

            if (!bone.parent().isEmpty())
            {
                entry.addProperty("parent", bone.parent());
            }

            bones.add(entry);
        }

        object.addProperty("id", model.id());
        object.add("bones", bones);
        object.add("shape_keys", ValueTreeJson.toArray(model.shapeKeys()));
        object.add("animations", ValueTreeJson.toArray(model.animations()));

        return object;
    }

    private CatalogTools()
    {}
}
