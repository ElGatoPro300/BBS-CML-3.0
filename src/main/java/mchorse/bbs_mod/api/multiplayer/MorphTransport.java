package mchorse.bbs_mod.api.multiplayer;

import mchorse.bbs_mod.forms.forms.Form;

import java.util.UUID;

/**
 * External morph synchronization transport hook for client addons (e.g., friend relays
 * or third-party bridges on servers without BBS installed).
 */
public interface MorphTransport
{
    /**
     * Called when the local player changes their morph while connected to a server
     * without BBS installed.
     *
     * @param playerId UUID of the local player.
     * @param form The new morph form, or {@code null} when demorphing.
     */
    void onLocalMorphChanged(UUID playerId, Form form);

    /**
     * Called when the local player triggers a form animation state while connected
     * to a server without BBS installed.
     *
     * @param playerId UUID of the local player.
     * @param triggerId Trigger identifier.
     * @param type Trigger target type (morph, main hand, off hand).
     */
    default void onLocalFormTrigger(UUID playerId, String triggerId, int type)
    {}
}
