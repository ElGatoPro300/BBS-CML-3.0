package mchorse.bbs_mod.collab.permissions;

import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.creator.UICreatorPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureManagerPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.model.UIModelSettingsPanel;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.ui.particles.UIParticleSchemePanel;
import mchorse.bbs_mod.ui.utility.audio.UIAudioEditorPanel;

import net.minecraft.client.MinecraftClient;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Client-side mirror of the active player's {@code /bbsop} level and domain whitelist.
 *
 * <p>Disconnected or singleplayer local sessions without an enforcing server sync stay unlocked;
 * multiplayer sessions default to Level 0 until the server sync packet arrives.</p>
 */
public final class BbsOpClientState
{
    private static int level = BbsOpStore.LEVEL_VIEW_ONLY;
    private static boolean whitelistMode = false;
    private static final EnumSet<BbsOpDomain> ALLOWED = EnumSet.noneOf(BbsOpDomain.class);
    private static boolean synced = false;

    public static void reset()
    {
        level = BbsOpStore.LEVEL_VIEW_ONLY;
        whitelistMode = false;
        ALLOWED.clear();
        synced = false;
    }

    public static void applySync(int newLevel, boolean whitelist, Set<BbsOpDomain> domains)
    {
        level = BbsOpStore.clampLevel(newLevel);
        whitelistMode = whitelist;
        ALLOWED.clear();

        if (domains != null)
        {
            ALLOWED.addAll(domains);
        }

        synced = true;
    }

    public static boolean isConnected()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client == null || client.getNetworkHandler() == null || !ClientNetwork.isIsBBSModOnServer())
        {
            return false;
        }

        return !client.isIntegratedServerRunning() || synced;
    }

    public static int getLevel()
    {
        return isConnected() ? level : BbsOpStore.LEVEL_ADMIN;
    }

    public static boolean isReadOnly()
    {
        return isConnected() && level <= BbsOpStore.LEVEL_VIEW_ONLY;
    }

    public static boolean isWhitelistMode()
    {
        return isConnected() && whitelistMode;
    }

    public static Set<BbsOpDomain> getAllowedDomains()
    {
        return Collections.unmodifiableSet(ALLOWED);
    }

    public static boolean canUsePanels()
    {
        return !isConnected() || level >= BbsOpStore.LEVEL_EDITOR;
    }

    public static boolean canInviteCoop()
    {
        return isConnected() && level >= BbsOpStore.LEVEL_EDITOR;
    }

    public static boolean canEdit(BbsOpDomain domain)
    {
        if (!isConnected())
        {
            return true;
        }

        if ((domain == BbsOpDomain.FILM || domain == BbsOpDomain.RECORD) && AssetLockClient.isCurrentFilmLocked())
        {
            return false;
        }

        if (level <= BbsOpStore.LEVEL_VIEW_ONLY)
        {
            return false;
        }

        if (level >= BbsOpStore.LEVEL_ADMIN)
        {
            return true;
        }

        return !whitelistMode || (domain != null && ALLOWED.contains(domain));
    }

    public static boolean canRecord()
    {
        return canEdit(BbsOpDomain.RECORD);
    }

    public static BbsOpDomain domainForPanel(UIDashboardPanel panel)
    {
        if (panel instanceof UIFilmPanel)
        {
            return BbsOpDomain.FILM;
        }

        if (panel instanceof UIMorphingPanel)
        {
            return BbsOpDomain.MORPH;
        }

        if (panel instanceof UIModelBlockPanel)
        {
            return BbsOpDomain.MODEL_BLOCKS;
        }

        if (panel instanceof UITextureManagerPanel)
        {
            return BbsOpDomain.TEXTURES;
        }

        if (panel instanceof UIParticleSchemePanel)
        {
            return BbsOpDomain.PARTICLES;
        }

        if (panel instanceof UIModelSettingsPanel)
        {
            return BbsOpDomain.MODEL_EDITOR;
        }

        if (panel instanceof UIAudioEditorPanel)
        {
            return BbsOpDomain.AUDIO;
        }

        return null;
    }

    public static boolean canEditPanel(UIDashboardPanel panel)
    {
        if (!canUsePanels())
        {
            return false;
        }

        BbsOpDomain domain = domainForPanel(panel);

        if (domain != null)
        {
            return canEdit(domain);
        }

        if (panel instanceof UICreatorPanel)
        {
            return level >= BbsOpStore.LEVEL_ADMIN || !isConnected();
        }

        return true;
    }

    public static IKey getDomainLabel(BbsOpDomain domain)
    {
        if (domain == null)
        {
            return UIKeys.COLLAB_BBSOP_VIEW_ONLY;
        }

        return switch (domain)
        {
            case AUDIO -> UIKeys.COLLAB_BBSOP_DOMAIN_AUDIO;
            case FILM -> UIKeys.COLLAB_BBSOP_DOMAIN_FILM;
            case MODEL_BLOCKS -> UIKeys.COLLAB_BBSOP_DOMAIN_MODEL_BLOCKS;
            case MODEL_EDITOR -> UIKeys.COLLAB_BBSOP_DOMAIN_MODEL_EDITOR;
            case MORPH -> UIKeys.COLLAB_BBSOP_DOMAIN_MORPH;
            case PARTICLES -> UIKeys.COLLAB_BBSOP_DOMAIN_PARTICLES;
            case RECORD -> UIKeys.COLLAB_BBSOP_DOMAIN_RECORD;
            case TEXTURES -> UIKeys.COLLAB_BBSOP_DOMAIN_TEXTURES;
            case UPLOAD -> UIKeys.COLLAB_BBSOP_DOMAIN_UPLOAD;
        };
    }

    private BbsOpClientState()
    {}
}
