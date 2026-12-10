package mchorse.bbs_mod.api.client.multiplayer;

import mchorse.bbs_mod.api.multiplayer.MorphTransportRegistry;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ClientNetwork;

import net.minecraft.entity.player.PlayerEntity;

/**
 * Public client-side facade for reading/applying local visual morphs and accessing the
 * external {@link MorphTransportRegistry}.
 */
public final class ClientMorphApi
{
    private static final MorphTransportRegistry TRANSPORTS = new MorphTransportRegistry();

    public static MorphTransportRegistry getTransports()
    {
        return TRANSPORTS;
    }

    public static Form getMorph(PlayerEntity player)
    {
        if (player == null)
        {
            return null;
        }

        Morph morph = Morph.getMorph(player);

        return morph == null ? null : morph.getForm();
    }

    /**
     * Applies a visual-only morph locally to any client-side player entity without sending
     * network packets. Intended for external morph transports/relays on servers without BBS.
     */
    public static void setLocalMorph(PlayerEntity player, Form form)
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
    }

    /**
     * Requests a morph change for the local player: sends it to the BBS server when
     * connected to one, or applies it locally and notifies registered {@code MorphTransport}s
     * when on a server without BBS.
     */
    public static void requestLocalPlayerMorph(Form form)
    {
        ClientNetwork.sendPlayerForm(form);
    }

    private ClientMorphApi()
    {}
}
