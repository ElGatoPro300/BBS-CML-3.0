package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.api.client.editor.DocumentEditorApi;
import mchorse.bbs_mod.api.client.editor.DocumentEditorApi.Kind;
import mchorse.bbs_mod.mcp.server.ClientThreadCall;

import com.google.gson.JsonObject;

import java.util.List;

/** Particle effects and the settings of models, which are opened, changed and saved in the same way. */
public final class DocumentTools
{
    private static final int OPEN_TRIES = 100;
    private static final long OPEN_WAIT_MS = 100L;

    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool("document_list", "Ids of the particle effects or of the models whose settings can be edited.",
            McpPermission.READ, createKind().build(), (arguments) ->
        {
            List<String> ids = ClientThreadCall.await(() -> DocumentEditorApi.list(getKind(arguments)));

            return McpToolResult.json(CatalogTools.page(ids, 0, ids.size()));
        }));

        registry.register(new McpTool("document_open", "Shows a particle effect, or the settings of a model, in its editor. What was open there is saved first, as when the user changes it.",
            McpPermission.EDIT, createKind().string("id", "Id of the document").build(), DocumentTools::open));

        registry.register(new McpTool("document_read", "Data of the document that is on screen, with the changes that are not saved yet.",
            McpPermission.READ, createKind().optional()
                .bool("all", "Only for models: list every setting with its type and value, also the ones that the model leaves by default").build(),
            (arguments) -> McpToolResult.json(ClientThreadCall.run(() -> read(arguments)))));

        registry.register(new McpTool("document_edit", "Changes the document that is on screen, as one step to undo. It is not saved until document_action does it.",
            McpPermission.EDIT, createKind().data("data", DataPatch.DESCRIPTION).build(),
            (arguments) -> McpToolResult.text(ClientThreadCall.run(() -> edit(arguments)))));

        registry.register(new McpTool("document_action", "Saves the document that is on screen, or undoes or redoes its last step.",
            McpPermission.EDIT, createKind().choice("action", "What to do", List.of("save", "undo", "redo")).build(), (arguments) ->
        {
            ClientThreadCall.run(() -> act(getKind(arguments), arguments.get("action").getAsString()));

            return McpToolResult.text("Done");
        }));
    }

    private static JsonSchemaBuilder createKind()
    {
        return new JsonSchemaBuilder().choice("kind", "Particle effects, or settings of models", List.of("particles", "models"));
    }

    private static Kind getKind(JsonObject arguments)
    {
        return arguments.get("kind").getAsString().equals("models") ? Kind.MODELS : Kind.PARTICLES;
    }

    private static McpToolResult open(JsonObject arguments) throws InterruptedException
    {
        Kind kind = getKind(arguments);
        String id = arguments.get("id").getAsString();

        if (!ClientThreadCall.await(() -> DocumentEditorApi.list(kind)).contains(id))
        {
            throw new McpToolException("There is no " + id + " in " + arguments.get("kind").getAsString());
        }

        ClientThreadCall.run(() -> DocumentEditorApi.open(kind, id));

        for (int i = 0; i < OPEN_TRIES; i++)
        {
            if (id.equals(ClientThreadCall.run(() -> DocumentEditorApi.getOpenId(kind))))
            {
                return McpToolResult.text("Opened " + id);
            }

            Thread.sleep(OPEN_WAIT_MS);
        }

        throw new McpToolException("The editor did not open " + id);
    }

    private static JsonObject read(JsonObject arguments)
    {
        Kind kind = getKind(arguments);

        if (kind == Kind.MODELS && McpArguments.getBool(arguments, "all", false))
        {
            return ValueTreeJson.describe(DocumentEditorApi.getModelSettings(), List.of(), 2, 0, 500);
        }

        JsonObject object = new JsonObject();

        object.addProperty("id", DocumentEditorApi.getOpenId(kind));
        object.add("data", DataJson.toJson(DocumentEditorApi.read(kind)));

        return ValueTreeJson.limit(object);
    }

    private static String edit(JsonObject arguments)
    {
        Kind kind = getKind(arguments);
        JsonObject patch = McpArguments.getObject(arguments, "data");

        DocumentEditorApi.write(kind, DataPatch.apply(DocumentEditorApi.read(kind), patch));

        if (kind == Kind.MODELS)
        {
            /* A model keeps any key, so a wrong name would look as if it had worked */
            List<String> unknown = patch.keySet().stream().filter((key) -> DocumentEditorApi.getModelSettings().get(key) == null).toList();

            if (!unknown.isEmpty())
            {
                return "Done, but these are not in the list of settings and may do nothing: " + String.join(", ", unknown) + ". Read the document with all to see the list";
            }
        }

        return DataPatch.isApplied(DataJson.toJson(DocumentEditorApi.read(kind)), patch) ? "Done"
            : "Done, but some of the data was not taken as it was given: read the document to see what it has now";
    }

    private static void act(Kind kind, String action)
    {
        switch (action)
        {
            case "undo" -> DocumentEditorApi.undo(kind);
            case "redo" -> DocumentEditorApi.redo(kind);
            default -> DocumentEditorApi.save(kind);
        }
    }

    private DocumentTools()
    {}
}
