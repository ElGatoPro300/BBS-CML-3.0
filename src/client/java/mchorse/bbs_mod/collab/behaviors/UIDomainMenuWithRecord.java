package mchorse.bbs_mod.collab.behaviors;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.network.CollabPermissionClientNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Stays-open domain toggle menu allowing managers to inspect and adjust a level-1
 * player's editable {@link BbsOpDomain} whitelist directly from the behavior log panel.
 */
public class UIDomainMenuWithRecord
{
    public static UISimpleContextMenu build(PlayerRecord record, Runnable onChanged)
    {
        if (record == null || record.id == null)
        {
            return null;
        }

        ContextMenuManager manager = new ContextMenuManager();

        for (BbsOpDomain domain : BbsOpDomain.values())
        {
            manager.action(new DomainToggleAction(domainLabel(domain), domain, record, onChanged));
        }

        return manager.create();
    }

    public static IKey domainLabel(BbsOpDomain domain)
    {
        return switch (domain)
        {
            case MORPH -> UIKeys.COLLAB_BBSOP_DOMAIN_MORPH;
            case FILM -> UIKeys.COLLAB_BBSOP_DOMAIN_FILM;
            case RECORD -> UIKeys.COLLAB_BBSOP_DOMAIN_RECORD;
            case MODEL_BLOCKS -> UIKeys.COLLAB_BBSOP_DOMAIN_MODEL_BLOCKS;
            case PARTICLES -> UIKeys.COLLAB_BBSOP_DOMAIN_PARTICLES;
            case MODEL_EDITOR -> UIKeys.COLLAB_BBSOP_DOMAIN_MODEL_EDITOR;
            case TEXTURES -> UIKeys.COLLAB_BBSOP_DOMAIN_TEXTURES;
            case AUDIO -> UIKeys.COLLAB_BBSOP_DOMAIN_AUDIO;
            case UPLOAD -> UIKeys.COLLAB_BBSOP_DOMAIN_UPLOAD;
        };
    }

    private static Set<BbsOpDomain> parseGrants(String raw)
    {
        if (raw == null)
        {
            return null;
        }

        Set<BbsOpDomain> parsed = EnumSet.noneOf(BbsOpDomain.class);

        if (!raw.isEmpty())
        {
            for (String token : raw.split(","))
            {
                BbsOpDomain domain = BbsOpDomain.byId(token.trim());

                if (domain != null)
                {
                    parsed.add(domain);
                }
            }
        }

        return parsed;
    }

    private static String serializeGrants(Set<BbsOpDomain> grants)
    {
        if (grants == null)
        {
            return null;
        }

        return grants.stream().map((d) -> d.id).collect(Collectors.joining(","));
    }

    private UIDomainMenuWithRecord()
    {}

    private static final class DomainToggleAction extends ContextAction
    {
        private final BbsOpDomain domain;
        private final PlayerRecord record;

        private DomainToggleAction(IKey label, BbsOpDomain domain, PlayerRecord record, Runnable onChanged)
        {
            super(Icons.NONE, label, null);

            this.domain = domain;
            this.record = record;
            this.runnable = () -> this.toggle(onChanged);
        }

        @Override
        public boolean closesMenu()
        {
            return false;
        }

        @Override
        public int getWidth(FontRenderer font)
        {
            return Math.max(super.getWidth(font), 160) + 20;
        }

        @Override
        public void render(UIContext context, FontRenderer font, int x, int y, int w, int h, boolean hover, boolean selected)
        {
            this.renderBackground(context, x, y, w, h, hover, selected);

            boolean allowed = this.isAllowed();
            int checkX = x + 6;
            int checkY = y + h / 2 - 5;

            context.batcher.box(checkX, checkY, checkX + 10, checkY + 10, Colors.A50);
            context.batcher.outline(checkX, checkY, checkX + 10, checkY + 10, allowed ? Colors.setA(BBSSettings.primaryColor.get(), 1F) : Colors.GRAY);

            if (allowed)
            {
                context.batcher.icon(Icons.CHECKMARK, checkX - 3, checkY - 3, 0F, 0F);
            }

            context.batcher.text(this.label.get(), x + 22, y + (h - font.getHeight()) / 2 + 1, allowed ? Colors.WHITE : Colors.GRAY, false);
        }

        private boolean isAllowed()
        {
            Set<BbsOpDomain> grants = parseGrants(this.record.bbsGrants);

            return grants == null || grants.contains(this.domain);
        }

        private void toggle(Runnable onChanged)
        {
            Set<BbsOpDomain> grants = parseGrants(this.record.bbsGrants);
            boolean currentlyAllowed = grants == null || grants.contains(this.domain);
            boolean nextAllowed = !currentlyAllowed;

            if (grants == null)
            {
                grants = EnumSet.allOf(BbsOpDomain.class);
            }

            if (nextAllowed)
            {
                grants.add(this.domain);
            }
            else
            {
                grants.remove(this.domain);
            }

            this.record.bbsGrants = serializeGrants(grants);
            CollabPermissionClientNetwork.sendSetBbsOpGrant(this.record.id, this.domain.id, nextAllowed);

            if (onChanged != null)
            {
                onChanged.run();
            }
        }
    }
}
