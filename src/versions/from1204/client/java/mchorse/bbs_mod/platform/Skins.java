package mchorse.bbs_mod.platform;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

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

    public static ResourceLocation texture(PlayerInfo entry)
    {
        return entry.getSkin().texture();
    }

    public static ResourceLocation defaultTexture(UUID player)
    {
        return DefaultPlayerSkin.get(player).texture();
    }

    public static ResourceLocation elytra(AbstractClientPlayer player)
    {
        return player.getSkin().elytraTexture();
    }

    public static ResourceLocation cape(AbstractClientPlayer player)
    {
        return player.getSkin().capeTexture();
    }
}
