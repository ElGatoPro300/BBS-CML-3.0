package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.collab.network.CollabLockClientNetwork;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;

/**
 * Shared UI entry points and lock badges for level-2 per-asset lock management.
 */
public final class AssetLockUi
{
    private static final int TOP_LOCKED = 0xCC_5A5A5A;
    private static final int BOT_LOCKED = 0xCC_3A3A3A;

    public static IKey lockActionLabel(AssetLockType type)
    {
        return type == AssetLockType.FILM ? UIKeys.COLLAB_LOCKS_MENU_LOCK_FILM : UIKeys.COLLAB_LOCKS_MENU_LOCK_MODEL;
    }

    public static void openMenu(UIContext context, AssetLockType type, String assetId)
    {
        if (context == null || !AssetLockClient.canManage() || type == null || assetId == null || assetId.isEmpty())
        {
            return;
        }

        AssetLock lock = AssetLockClient.get(type, assetId);

        context.replaceContextMenu((menu) ->
        {
            menu.action(Icons.LOCKED, UIKeys.COLLAB_LOCKS_MENU_ALL, () ->
            {
                apply(type, assetId, AssetLockMode.ALL, Collections.emptyMap());
            });

            if (lock != null && !lock.whitelist.isEmpty())
            {
                menu.action(Icons.USER, UIKeys.COLLAB_LOCKS_MENU_WHITELIST_EDIT.format(String.valueOf(lock.whitelist.size())), () ->
                {
                    openPicker(context, type, assetId, AssetLockMode.WHITELIST, lock);
                });
            }
            else
            {
                menu.action(Icons.USER, UIKeys.COLLAB_LOCKS_MENU_WHITELIST, () ->
                {
                    openPicker(context, type, assetId, AssetLockMode.WHITELIST, lock);
                });
            }

            if (lock != null && !lock.blacklist.isEmpty())
            {
                menu.action(Icons.USER, UIKeys.COLLAB_LOCKS_MENU_BLACKLIST_EDIT.format(String.valueOf(lock.blacklist.size())), () ->
                {
                    openPicker(context, type, assetId, AssetLockMode.BLACKLIST, lock);
                });
            }
            else
            {
                menu.action(Icons.USER, UIKeys.COLLAB_LOCKS_MENU_BLACKLIST, () ->
                {
                    openPicker(context, type, assetId, AssetLockMode.BLACKLIST, lock);
                });
            }

            if (lock != null)
            {
                menu.action(Icons.UNLOCKED, UIKeys.COLLAB_LOCKS_MENU_UNLOCK, () ->
                {
                    AssetLockClient.removeLocal(type, assetId);
                    CollabLockClientNetwork.sendAssetLock(type, assetId, null, null);
                });
            }
        });
    }

    public static void openPicker(UIContext context, AssetLockType type, String assetId, AssetLockMode mode, AssetLock lock)
    {
        if (context == null || !AssetLockClient.canManage() || (mode != AssetLockMode.WHITELIST && mode != AssetLockMode.BLACKLIST))
        {
            return;
        }

        Map<UUID, String> initial = lock == null ? Collections.emptyMap() : lock.listFor(mode);
        IKey title = mode == AssetLockMode.WHITELIST
            ? UIKeys.COLLAB_LOCKS_PICKER_WHITELIST_TITLE
            : UIKeys.COLLAB_LOCKS_PICKER_BLACKLIST_TITLE;

        UIAssetLockPlayersPanel panel = new UIAssetLockPlayersPanel(title, initial, (selected) ->
        {
            apply(type, assetId, mode, selected);
        });

        UIOverlay.addOverlay(context, panel, panel.getPreferredWidth(), 0.5F);
    }

    public static void apply(AssetLockType type, String assetId, AssetLockMode mode, Map<UUID, String> members)
    {
        if (type == null || assetId == null)
        {
            return;
        }

        if (mode == null)
        {
            AssetLockClient.removeLocal(type, assetId);
        }
        else
        {
            Map<UUID, String> list = members == null ? Collections.emptyMap() : members;

            AssetLockClient.applyLocal(type, assetId, mode, list);
        }

        CollabLockClientNetwork.sendAssetLock(type, assetId, mode, members);
    }

    /**
     * Render either the denied grey overlay on a locked model cell or the owner/admin padlock
     * badge in the bottom-right corner.
     */
    public static void renderFormCellOverlay(Form form, UIContext context, int x1, int y1, int x2, int y2)
    {
        if (!(form instanceof ModelForm modelForm) || context == null)
        {
            return;
        }

        String id = modelForm.model.get();

        if (id == null || AssetLockClient.get(AssetLockType.MODEL, id) == null)
        {
            return;
        }

        int w = x2 - x1;
        int h = y2 - y1;

        if (AssetLockClient.isLockedForSelf(AssetLockType.MODEL, id))
        {
            context.batcher.gradientVBox(x1, y1, x2, y2, TOP_LOCKED, BOT_LOCKED);
            context.batcher.outlinedIcon(Icons.LOCKED, x1 + w / 2, y1 + h / 2 - 7, 0.5F, 0.5F);

            String label = UIKeys.COLLAB_LOCKS_BADGE_LOCKED.get();
            FontRenderer font = context.batcher.getFont();
            int tx = x1 + (w - font.getWidth(label)) / 2;
            int ty = y1 + (h - font.getHeight()) / 2 + 2;

            context.batcher.text(label, tx, ty, Colors.WHITE, true);

            return;
        }

        boolean own = AssetLockClient.isOwnLock(AssetLockType.MODEL, id);
        boolean manage = AssetLockClient.canManage();

        if (own || manage)
        {
            context.batcher.outlinedIcon(own ? Icons.LOCKED : Icons.UNLOCKED, x2 - 9, y2 - 9, 0.5F, 0.5F);
        }
    }

    /**
     * Render a padlock badge next to a film row or tile when locked for self, own, or manageable.
     */
    public static void renderFilmBadge(UIContext context, String filmId, float x, float y)
    {
        if (context == null || filmId == null || AssetLockClient.get(AssetLockType.FILM, filmId) == null)
        {
            return;
        }

        boolean locked = AssetLockClient.isLockedForSelf(AssetLockType.FILM, filmId);
        boolean own = AssetLockClient.isOwnLock(AssetLockType.FILM, filmId);
        boolean manage = AssetLockClient.canManage();

        if (locked || own || manage)
        {
            context.batcher.outlinedIcon(locked ? Icons.LOCKED : Icons.UNLOCKED, x, y, 0.5F, 0.5F);
        }
    }

    public static void notifyModelLocked(UIContext context)
    {
        if (context != null)
        {
            context.notifyError(UIKeys.COLLAB_LOCKS_NOTIFY_MODEL_LOCKED);
        }
    }

    public static void notifyFilmLocked(UIContext context)
    {
        if (context != null)
        {
            context.notifyError(UIKeys.COLLAB_LOCKS_NOTIFY_FILM_LOCKED);
        }
    }

    public static void notifyModelBlockLocked(UIContext context)
    {
        if (context != null)
        {
            context.notifyError(UIKeys.COLLAB_LOCKS_NOTIFY_MODEL_BLOCK_LOCKED);
        }
    }

    public static boolean isFilmEditableInList(String path, boolean folder)
    {
        if (path == null || path.isEmpty())
        {
            return true;
        }

        if (folder)
        {
            return !AssetLockClient.isFilmFolderLocked(path, Collections.emptyList());
        }

        return AssetLockClient.canEdit(AssetLockType.FILM, path);
    }

    private AssetLockUi()
    {}
}
