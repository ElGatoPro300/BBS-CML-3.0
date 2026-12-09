package mchorse.bbs_mod.api.adapter.multiplayer;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ServerNetwork;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Public server-side facade for reading and modifying player morphs with automatic
 * tracking synchronization.
 */
public final class ServerMorphApi
{
    public static Form getMorph(ServerPlayerEntity player)
    {
        if (player == null)
        {
            return null;
        }

        Morph morph = Morph.getMorph(player);

        return morph == null ? null : morph.getForm();
    }

    /**
     * Sets (or clears when {@code form == null}) a player's morph on the server and
     * broadcasts the update to all tracking clients.
     */
    public static void setMorph(ServerPlayerEntity player, Form form)
    {
        if (player == null)
        {
            return;
        }

        Morph morph = Morph.getMorph(player);

        if (morph != null)
        {
            morph.setForm(FormUtils.copy(form));
        }

        ServerNetwork.sendMorphToTracked(player, form);
    }

    private ServerMorphApi()
    {}
}
