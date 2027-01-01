package mchorse.bbs_mod.platform;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.UUID;

/** The skins of the players. */
public final class Skins
{
    private Skins()
    {}

    public static boolean isSlim(PlayerInfo entry)
    {
        return entry.getSkin().model() == PlayerSkin.Model.SLIM;
    }

    public static Identifier texture(PlayerInfo entry)
    {
        return entry.getSkin().texture();
    }

    public static Identifier defaultTexture(UUID player)
    {
        return DefaultPlayerSkin.get(player).texture();
    }

    public static Identifier elytra(AbstractClientPlayer player)
    {
        return player.getSkin().elytraTexture();
    }

    public static Identifier cape(AbstractClientPlayer player)
    {
        return player.getSkin().capeTexture();
    }
}
