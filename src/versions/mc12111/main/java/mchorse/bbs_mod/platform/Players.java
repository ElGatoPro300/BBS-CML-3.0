package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.film.replays.runtime.HandBobbingTimeline;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
        return player.level();
    }

    /** The slot of the hotbar in the hand. */
    public static int selectedSlot(Player player)
    {
        return player.getInventory().getSelectedSlot();
    }

    public static void selectSlot(Player player, int slot)
    {
        player.getInventory().setSelectedSlot(slot);
    }

    public static String name(GameProfile profile)
    {
        return profile.name();
    }

    public static UUID id(GameProfile profile)
    {
        return profile.id();
    }

    /** @return the profile of a player that may not be in the server, or {@code null} */
    public static GameProfile find(MinecraftServer server, String name)
    {
        return server.services().nameToIdCache().get(name).map((entry) -> new GameProfile(entry.id(), entry.name())).orElse(null);
    }

    /** @return how the hand of the player swings while it walks, or {@code null} when only its camera knows it */
    public static HandBobbingTimeline.Frame bobbing(Player player)
    {
        return null;
    }
}
