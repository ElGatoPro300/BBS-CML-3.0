package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Lock controls mounted below {@code lookAt} inside {@link mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel}
 * for level-2 administrators.
 */
public class UIModelBlockLockSection extends UIElement
{
    private static final int COLLAPSED = 14;
    private static final int EXPANDED = 64;

    private final Supplier<ModelBlockEntity> block;
    private final Runnable onResize;

    private final UIToggle lockToggle;
    private final UIElement lists;
    private final UIToggle whitelistToggle;
    private final UIToggle blacklistToggle;
    private final UIButton whitelistButton;
    private final UIButton blacklistButton;

    private boolean suppress;
    private boolean lastVisible;
    private int lastHeight = -1;

    public UIModelBlockLockSection(Supplier<ModelBlockEntity> block, Runnable onResize)
    {
        this.block = block;
        this.onResize = onResize;

        this.column(2).vertical().stretch();
        this.h(COLLAPSED);

        this.lockToggle = new UIToggle(UIKeys.COLLAB_LOCKS_MODEL_BLOCK_LOCK, (b) -> this.toggleLock(b.getValue()));
        this.lockToggle.tooltip(UIKeys.COLLAB_LOCKS_MODEL_BLOCK_ALL_HINT);
        this.whitelistToggle = new UIToggle(UIKeys.COLLAB_LOCKS_MODEL_BLOCK_WHITELIST, (b) -> this.toggleMode(AssetLockMode.WHITELIST, b.getValue()));
        this.blacklistToggle = new UIToggle(UIKeys.COLLAB_LOCKS_MODEL_BLOCK_BLACKLIST, (b) -> this.toggleMode(AssetLockMode.BLACKLIST, b.getValue()));
        this.whitelistButton = new UIButton(UIKeys.COLLAB_LOCKS_MODEL_BLOCK_WHITELIST_MEMBERS_OFF, (b) -> this.openList(AssetLockMode.WHITELIST));
        this.blacklistButton = new UIButton(UIKeys.COLLAB_LOCKS_MODEL_BLOCK_BLACKLIST_MEMBERS_OFF, (b) -> this.openList(AssetLockMode.BLACKLIST));

        UIElement whitelistColumn = UI.column(2, this.whitelistToggle, this.whitelistButton);
        UIElement blacklistColumn = UI.column(2, this.blacklistToggle, this.blacklistButton);

        whitelistColumn.h(44);
        blacklistColumn.h(44);

        this.lists = UI.row(4, whitelistColumn, blacklistColumn);
        this.lists.h(44);
        this.lists.setVisible(false);

        this.add(this.lockToggle, this.lists);
    }

    private String blockKey()
    {
        ModelBlockEntity entity = this.block.get();

        return entity == null ? null : AssetLockManager.modelBlockId(entity.getLevel(), entity.getBlockPos());
    }

    private void toggleLock(boolean value)
    {
        if (this.suppress)
        {
            return;
        }

        String key = this.blockKey();

        if (key == null)
        {
            return;
        }

        if (value)
        {
            AssetLockUi.apply(AssetLockType.MODEL_BLOCK, key, AssetLockMode.ALL, Collections.emptyMap());
        }
        else
        {
            AssetLockUi.apply(AssetLockType.MODEL_BLOCK, key, null, null);
        }

        this.refresh();
    }

    private void toggleMode(AssetLockMode mode, boolean value)
    {
        if (this.suppress)
        {
            return;
        }

        String key = this.blockKey();

        if (key == null)
        {
            return;
        }

        UIToggle other = mode == AssetLockMode.WHITELIST ? this.blacklistToggle : this.whitelistToggle;

        if (value)
        {
            other.setValue(false);
            AssetLockUi.apply(AssetLockType.MODEL_BLOCK, key, mode, this.members(mode));
        }
        else if (!other.getValue())
        {
            AssetLockUi.apply(AssetLockType.MODEL_BLOCK, key, AssetLockMode.ALL, Collections.emptyMap());
        }

        this.refresh();
    }

    private Map<UUID, String> members(AssetLockMode mode)
    {
        String key = this.blockKey();

        if (key == null)
        {
            return Collections.emptyMap();
        }

        AssetLock lock = AssetLockClient.get(AssetLockType.MODEL_BLOCK, key);

        return lock == null ? Collections.emptyMap() : lock.listFor(mode);
    }

    private void openList(AssetLockMode mode)
    {
        String key = this.blockKey();
        UIContext context = this.getContext();

        if (key == null || context == null)
        {
            return;
        }

        AssetLockUi.openPicker(context, AssetLockType.MODEL_BLOCK, key, mode, AssetLockClient.get(AssetLockType.MODEL_BLOCK, key));
    }

    public void refresh()
    {
        boolean visible = AssetLockClient.canManage() && this.block.get() != null;

        if (!visible)
        {
            if (this.isVisible())
            {
                this.setVisible(false);
                this.changed();
            }

            this.lastVisible = false;

            return;
        }

        if (!this.isVisible())
        {
            this.setVisible(true);
        }

        String key = this.blockKey();

        if (key == null)
        {
            return;
        }

        AssetLock lock = AssetLockClient.get(AssetLockType.MODEL_BLOCK, key);
        boolean locked = lock != null;

        this.suppress = true;
        this.lockToggle.setValue(locked);
        this.whitelistToggle.setValue(locked && lock.mode == AssetLockMode.WHITELIST);
        this.blacklistToggle.setValue(locked && lock.mode == AssetLockMode.BLACKLIST);
        this.suppress = false;

        this.lists.setVisible(locked);

        boolean white = this.whitelistToggle.getValue();
        boolean black = this.blacklistToggle.getValue();

        this.whitelistButton.setEnabled(white);
        this.blacklistButton.setEnabled(black);
        this.whitelistButton.textColor(white ? Colors.WHITE : Colors.GRAY, white);
        this.blacklistButton.textColor(black ? Colors.WHITE : Colors.GRAY, black);

        int whitelistCount = lock == null ? 0 : lock.whitelist.size();
        int blacklistCount = lock == null ? 0 : lock.blacklist.size();

        this.whitelistButton.label = white
            ? UIKeys.COLLAB_LOCKS_MODEL_BLOCK_WHITELIST_MEMBERS.format(String.valueOf(whitelistCount))
            : UIKeys.COLLAB_LOCKS_MODEL_BLOCK_WHITELIST_MEMBERS_OFF;
        this.blacklistButton.label = black
            ? UIKeys.COLLAB_LOCKS_MODEL_BLOCK_BLACKLIST_MEMBERS.format(String.valueOf(blacklistCount))
            : UIKeys.COLLAB_LOCKS_MODEL_BLOCK_BLACKLIST_MEMBERS_OFF;

        int height = locked ? EXPANDED : COLLAPSED;

        if (this.lastHeight != height)
        {
            this.lastHeight = height;
            this.lastVisible = true;
            this.h(height);
            this.changed();
        }
        else if (!this.lastVisible)
        {
            this.lastVisible = true;
            this.changed();
        }
    }

    private void changed()
    {
        if (this.onResize != null)
        {
            this.onResize.run();
        }
    }
}
