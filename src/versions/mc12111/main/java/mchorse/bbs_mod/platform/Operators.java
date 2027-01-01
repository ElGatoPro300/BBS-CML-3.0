package mchorse.bbs_mod.platform;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.players.NameAndId;

import com.mojang.authlib.GameProfile;

/** Who can use the commands of the operators. */
public final class Operators
{
    private Operators()
    {}

    /** @param level from 0, for everybody, to 4, for the owners of the server */
    public static boolean allows(CommandSourceStack source, int level)
    {
        return source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.byId(level)));
    }

    public static boolean has(MinecraftServer server, GameProfile profile)
    {
        return server.getPlayerList().isOp(new NameAndId(profile));
    }

    public static void add(MinecraftServer server, GameProfile profile)
    {
        server.getPlayerList().op(new NameAndId(profile));
    }

    public static void remove(MinecraftServer server, GameProfile profile)
    {
        server.getPlayerList().deop(new NameAndId(profile));
    }

    /** Whether it is the player that opened the world. */
    public static boolean isOwner(MinecraftServer server, GameProfile profile)
    {
        return server.isSingleplayerOwner(new NameAndId(profile));
    }
}
