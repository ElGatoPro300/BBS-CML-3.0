package mchorse.bbs_mod.collab.coop;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import mchorse.bbs_mod.ui.utils.keys.InputCodes;

/**
 * Keybinds for responding to incoming cooperative recording invitations.
 * Registered under {@code film_controller} in {@code keybinds.json}.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
@Environment(EnvType.CLIENT)
public final class CoopKeys
{
    public static final KeyCombo COOP_ACCEPT = new KeyCombo("coop_accept", UIKeys.COLLAB_COOP_KEY_ACCEPT, InputCodes.KEY_Y).categoryKey("film_controller");
    public static final KeyCombo COOP_DENY = new KeyCombo("coop_deny", UIKeys.COLLAB_COOP_KEY_DENY, InputCodes.KEY_N).categoryKey("film_controller");

    private CoopKeys()
    {}
}
