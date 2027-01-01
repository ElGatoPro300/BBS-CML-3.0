package mchorse.bbs_mod.platform;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;

import java.util.UUID;

/** The skins of the players. */
public final class Skins
{
    private Skins()
    {}

    public static boolean isSlim(PlayerInfo entry)
    {
        return entry.getSkin().model() == PlayerModelType.SLIM;
    }

    public static Identifier texture(PlayerInfo entry)
    {
        return entry.getSkin().body().texturePath();
    }

    public static Identifier defaultTexture(UUID player)
    {
        return DefaultPlayerSkin.get(player).body().texturePath();
    }

    public static Identifier elytra(AbstractClientPlayer player)
    {
        return path(player.getSkin().elytra());
    }

    public static Identifier cape(AbstractClientPlayer player)
    {
        return path(player.getSkin().cape());
    }

    private static Identifier path(ClientAsset.Texture picture)
    {
        return picture == null ? null : picture.texturePath();
    }
}
