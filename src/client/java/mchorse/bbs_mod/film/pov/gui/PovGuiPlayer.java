package mchorse.bbs_mod.film.pov.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.recipebook.ClientRecipeBook;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.stat.StatHandler;
import net.minecraft.util.PlayerInput;

import java.util.List;

/** A GUI-only player owns isolated slots/recipes and is never added to the client world or ticked. */
public final class PovGuiPlayer extends ClientPlayerEntity
{
    private long blockedPackets;
    private long blockedScreens;

    public PovGuiPlayer(MinecraftClient client)
    {
        super(client, client.world, client.getNetworkHandler(), new StatHandler(), new ClientRecipeBook(), PlayerInput.DEFAULT, false);
        this.setSilent(true);
    }

    public void blockPacket()
    {
        this.blockedPackets++;
    }

    /** Client-only presentation snapshots replace effects instead of merging durations/amplifiers. */
    public void setEffects(List<StatusEffectInstance> effects)
    {
        this.getActiveStatusEffects().clear();
        for (StatusEffectInstance effect : effects)
        {
            this.setStatusEffect(effect, null);
        }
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
