package mchorse.bbs_mod.mcp.server;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.mcp.rules.McpRules;
import mchorse.bbs_mod.storage.ClientServerFilmStorage;
import mchorse.bbs_mod.storage.ServerStorageKey;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;

import com.google.gson.JsonObject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/** The rules of this game, and which ones belong to the world that is open. */
public final class McpRulesFiles
{
    private static final Logger LOGGER = LoggerFactory.getLogger(McpRulesFiles.class);

    private static final String ABOUT = "The user wrote these rules for you: follow them in everything you do here. The ones of the world win over the general ones";

    public static McpRules create()
    {
        return new McpRules(BBSMod.getLocalPath("mcp_rules.md").toPath(), BBSMod.getLocalPath("mcp_rules").toPath());
    }

    /** @return the key of the open world or server, or null when there is none */
    public static String getWorld()
    {
        Minecraft client = Minecraft.getInstance();

        if (client.level == null)
        {
            return null;
        }

        IntegratedServer server = client.getSingleplayerServer();

        if (server == null)
        {
            return "server-" + ClientServerFilmStorage.getCurrentServerKey();
        }

        String folder = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();

        /* The clean name loses the letters of many languages, so two worlds could end up with the same one */
        return "world-" + ServerStorageKey.fromAddress(folder, null) + "-" + Integer.toHexString(folder.hashCode());
    }

    /** @return the rules for a client, or null when there are none. On the client thread */
    public static JsonObject describe()
    {
        String general = read(null);
        String world = getWorld();
        String own = world == null ? "" : read(world);

        if (general.isEmpty() && own.isEmpty())
        {
            return null;
        }

        JsonObject rules = new JsonObject();

        rules.addProperty("about", ABOUT);

        if (!general.isEmpty())
        {
            rules.addProperty("general", general);
        }

        if (!own.isEmpty())
        {
            rules.addProperty("world", own);
        }

        return rules;
    }

    /** What a client is told when it connects. The rules of the world are left for later, since it can change. On any thread */
    static String createInstructions(String base)
    {
        String general = read(null);

        return general.isEmpty() ? base : base + "\n\nThe user wrote these rules for you: follow them in everything you do here.\n\n" + general;
    }

    private static String read(String world)
    {
        try
        {
            return McpRules.shorten(create().load(world));
        }
        catch (IOException exception)
        {
            LOGGER.error("Could not read the MCP rules", exception);

            return "";
        }
    }

    private McpRulesFiles()
    {}
}
