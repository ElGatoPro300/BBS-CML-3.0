package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.film.replays.runtime.HandBobbingTimeline;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.entity.player.Player;

import com.mojang.authlib.GameProfile;

import java.util.UUID;

/** What the players have: their world, their profile and the slot they hold. */
public final class Players
{
    private Players()
    {}

    public static ServerLevel world(ServerPlayer player)
    {
        return player.serverLevel();
    }

    /** The slot of the hotbar in the hand. */
    public static int selectedSlot(Player player)
    {
        return player.getInventory().selected;
    }

    public static void selectSlot(Player player, int slot)
    {
        player.getInventory().selected = slot;
    }

    public static String name(GameProfile profile)
    {
        return profile.getName();
    }

    public static UUID id(GameProfile profile)
    {
        return profile.getId();
    }

    /** @return the profile of a player that may not be in the server, or {@code null} */
    public static GameProfile find(MinecraftServer server, String name)
    {
        GameProfileCache cache = server.getProfileCache();

        return cache == null ? null : cache.get(name).orElse(null);
    }

    /** @return how the hand of the player swings while it walks, or {@code null} when only its camera knows it */
    public static HandBobbingTimeline.Frame bobbing(Player player)
    {
        return new HandBobbingTimeline.Frame(EntityActions.walked(player), player.bob);
    }
}
