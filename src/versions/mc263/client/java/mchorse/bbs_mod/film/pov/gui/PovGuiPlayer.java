package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.client.render.PreviewEntityIds;

import net.minecraft.client.ClientRecipeBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.ChatAbilities;
import net.minecraft.client.player.ItemActivation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Input;

import java.util.List;

/** A GUI-only player owns isolated slots/recipes and is never added to the client world or ticked. */
public final class PovGuiPlayer extends LocalPlayer
{
    private long blockedPackets;
    private long blockedScreens;

    public PovGuiPlayer(Minecraft client)
    {
        super(client, client.level, client.getConnection(), new StatsCounter(), new ClientRecipeBook(), Input.EMPTY, false, ChatAbilities.NO_RESTRICTIONS, new ItemActivation());
        PreviewEntityIds.assign(this);
        this.setSilent(true);
    }

    public void blockPacket()
    {
        this.blockedPackets++;
    }

    /** Client-only presentation snapshots replace effects instead of merging durations/amplifiers. */
    public void setEffects(List<MobEffectInstance> effects)
    {
        this.getActiveEffectsMap().clear();
        for (MobEffectInstance effect : effects)
        {
            this.forceAddEffect(effect, null);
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
