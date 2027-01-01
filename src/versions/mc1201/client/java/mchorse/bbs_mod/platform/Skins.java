package mchorse.bbs_mod.platform;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** The skins of the players. */
public final class Skins
{
    private Skins()
    {}

    public static boolean isSlim(PlayerInfo entry)
    {
        return "slim".equals(entry.getModelName());
    }

    public static ResourceLocation texture(PlayerInfo entry)
    {
        return entry.getSkinLocation();
    }

    public static ResourceLocation defaultTexture(UUID player)
    {
        return DefaultPlayerSkin.getDefaultSkin(player);
    }

    public static ResourceLocation elytra(AbstractClientPlayer player)
    {
        return player.getElytraTextureLocation();
    }

    public static ResourceLocation cape(AbstractClientPlayer player)
    {
        return player.getCloakTextureLocation();
    }
}
