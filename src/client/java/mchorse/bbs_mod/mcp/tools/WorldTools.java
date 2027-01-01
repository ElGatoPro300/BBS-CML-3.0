package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.mcp.server.ChatCollector;
import mchorse.bbs_mod.mcp.server.ClientThreadCall;
import mchorse.bbs_mod.mcp.server.McpLimitsGuard;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.WorldTimes;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.Comparator;
import java.util.List;

/** The world of the player, as they see it and with what they are allowed to do in it. */
public final class WorldTools
{
    private static final int MAX_ENTITIES = 100;
    private static final int MAX_COMMAND = 32000;

    /** Commands have no end that the client can see: this is how long their answers usually take */
    private static final long ANSWER_MS = 700L;

    private final ChatCollector chat;

    public WorldTools(ChatCollector chat)
    {
        this.chat = chat;
    }

    public void register(McpToolRegistry registry)
    {
        registry.register(new McpTool("world_info", "The world around the player: dimension, position, time, weather and the entities that are near.",
            McpPermission.READ, new JsonSchemaBuilder().optional().integer("radius", "Distance to look for entities, 16 blocks by default", 0L, 128L).build(),
            (arguments) -> McpToolResult.json(ClientThreadCall.run(() -> describe(McpArguments.getInt(arguments, "radius", 16))))));

        registry.register(new McpTool("world_command", "Runs one Minecraft command as the player, with their permissions, once the user accepts it in the game. It gives back what the chat answers.",
            McpPermission.WORLD, new JsonSchemaBuilder().string("command", "The command, with or without the first /").build(), (arguments) ->
        {
            getCommand(arguments);

            return true;
        }, this::run));
    }

    private static JsonObject describe(int radius)
    {
        LocalPlayer player = requirePlayer();
        ClientLevel world = (ClientLevel) player.level();
        JsonObject info = new JsonObject();
        JsonArray entities = new JsonArray();
        List<Entity> near = world.getEntities(player, player.getBoundingBox().inflate(radius)).stream()
            .sorted(Comparator.comparingDouble(player::distanceToSqr)).toList();

        info.addProperty("dimension", Ids.of(world.dimension()).toString());
        info.add("position", toArray(player.position()));
        info.addProperty("yaw", player.getYRot());
        info.addProperty("pitch", player.getXRot());
        info.addProperty("block_below", BuiltInRegistries.BLOCK.getKey(world.getBlockState(player.blockPosition().below()).getBlock()).toString());
        info.addProperty("biome", world.getBiome(player.blockPosition()).unwrapKey().map((key) -> Ids.of(key).toString()).orElse(""));
        info.addProperty("time_of_day", WorldTimes.ofDay(world) % 24000L);
        info.addProperty("raining", world.isRaining());
        info.addProperty("thundering", world.isThundering());
        info.addProperty("creative", player.getAbilities().instabuild);
        info.addProperty("entity_count", near.size());

        for (Entity entity : near.subList(0, Math.min(MAX_ENTITIES, near.size())))
        {
            JsonObject entry = new JsonObject();

            entry.addProperty("type", BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
            entry.addProperty("name", entity.getName().getString());
            entry.add("position", toArray(entity.position()));
            entities.add(entry);
        }

        info.add("entities", entities);

        return info;
    }

    /** One at a time, so each command gets its own answer */
    private synchronized McpToolResult run(JsonObject arguments) throws InterruptedException
    {
        String text = getCommand(arguments);
        List<String> answer;

        this.chat.start();

        try
        {
            ClientThreadCall.run(() -> requirePlayer().connection.sendCommand(text));
            Thread.sleep(ANSWER_MS);
        }
        finally
        {
            answer = this.chat.stop();
        }

        JsonObject result = new JsonObject();

        result.add("chat", ValueTreeJson.toArray(answer));

        return McpToolResult.json(result);
    }

    /** @return the command without its slash, if it is one and the user lets it run */
    private static String getCommand(JsonObject arguments)
    {
        String command = arguments.get("command").getAsString().strip();
        String text = command.startsWith("/") ? command.substring(1).strip() : command;

        if (text.isEmpty() || text.length() > MAX_COMMAND || text.chars().anyMatch((character) -> character < ' ' || character == 127 || character == '\u00a7'))
        {
            throw new McpToolException("Not a command: it has to be one line, without control characters");
        }

        McpLimitsGuard.requireCommand(text);

        return text;
    }

    private static JsonArray toArray(Vec3 position)
    {
        JsonArray array = new JsonArray();

        array.add(position.x);
        array.add(position.y);
        array.add(position.z);

        return array;
    }

    private static LocalPlayer requirePlayer()
    {
        LocalPlayer player = Minecraft.getInstance().player;

        if (player == null)
        {
            throw new McpToolException("There is no world open");
        }

        return player;
    }
}
