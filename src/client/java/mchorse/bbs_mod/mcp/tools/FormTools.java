package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.client.multiplayer.ClientMorphApi;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.mcp.server.ClientThreadCall;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

import com.google.gson.JsonObject;

import java.util.List;

/** Forms: what each type has, and the one that the player wears. */
public final class FormTools
{
    private static final int MAX_PROPERTIES = 500;

    public static void register(McpToolRegistry registry)
    {
        registry.register(new McpTool("form_describe", "Properties of a type of form with their types and default values. A form is written as an object with its \"id\" and the properties that differ.",
            McpPermission.READ, new JsonSchemaBuilder().string("form", "Type of the form, one of bbs_catalog").build(), (arguments) ->
                McpToolResult.json(ClientThreadCall.run(() -> describe(arguments.get("form").getAsString())))));

        registry.register(new McpTool("player_form", "The form that the player is morphed into, or nothing.",
            McpPermission.READ, new JsonSchemaBuilder().build(), (arguments) ->
                McpToolResult.json(ValueTreeJson.limit(ClientThreadCall.run(FormTools::readMorph)))));

        registry.register(new McpTool("player_morph", "Morphs the player into a form, or back to normal without one.",
            McpPermission.EDIT, new JsonSchemaBuilder().optional().data("form", "Data of the form, with its \"id\"").build(), (arguments) ->
        {
            ClientThreadCall.run(() -> morph(arguments));

            return McpToolResult.text("Done");
        }));
    }

    private static JsonObject describe(String type)
    {
        Link link = Link.create(type);

        if (!BBSMod.getForms().getKeys().contains(link))
        {
            throw new McpToolException("There is no type of form " + type);
        }

        return ValueTreeJson.describe(BBSMod.getForms().create(link), List.of(), 1, 0, MAX_PROPERTIES);
    }

    private static JsonObject readMorph()
    {
        JsonObject object = new JsonObject();
        Form form = ClientMorphApi.getMorph(requirePlayer());

        if (form != null)
        {
            object.add("form", DataJson.toJson(FormUtils.toData(form)));
        }

        return object;
    }

    private static void morph(JsonObject arguments)
    {
        requirePlayer();

        if (!BbsOpClientState.canEdit(BbsOpDomain.MORPH))
        {
            throw new McpToolException("The server does not let this player morph");
        }

        Form form = null;

        if (arguments.has("form"))
        {
            form = FormUtils.fromData(DataPatch.apply(null, McpArguments.getObject(arguments, "form")));

            if (form == null)
            {
                throw new McpToolException("The data is not a form: it needs an \"id\" of bbs_catalog");
            }
        }

        ClientMorphApi.requestLocalPlayerMorph(form);
    }

    private static ClientPlayerEntity requirePlayer()
    {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (player == null)
        {
            throw new McpToolException("There is no world open");
        }

        return player;
    }

    private FormTools()
    {}
}
