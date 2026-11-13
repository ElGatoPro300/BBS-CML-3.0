package mchorse.bbs_mod.film.pov.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.recipebook.ClientRecipeBook;
import net.minecraft.stat.StatHandler;

/** A GUI-only player owns isolated slots/recipes and is never added to the client world or ticked. */
public final class PovGuiPlayer extends ClientPlayerEntity
{
    private long blockedPackets;
    private long blockedScreens;

    public PovGuiPlayer(MinecraftClient client)
    {
        super(client, client.world, client.getNetworkHandler(), new StatHandler(), new ClientRecipeBook(), false, false);
        this.setSilent(true);
    }

    public void blockPacket()
    {
        this.blockedPackets++;
    }

    public void blockScreen()
    {
        this.blockedScreens++;
    }

    public long getBlockedPackets()
    {
        return this.blockedPackets;
    }

    public long getBlockedScreens()
    {
        return this.blockedScreens;
    }
}
