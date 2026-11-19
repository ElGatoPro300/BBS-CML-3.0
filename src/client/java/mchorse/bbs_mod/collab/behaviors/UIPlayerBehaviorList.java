package mchorse.bbs_mod.collab.behaviors;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.locks.UIPlayerFaceRenderer;
import mchorse.bbs_mod.collab.network.CollabBehaviorClientNetwork;
import mchorse.bbs_mod.collab.network.CollabPermissionClientNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpStore;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Scrollable player directory in the Server Behaviors panel showing the "All players"
 * overview entry followed by players grouped under their {@code /bbsop} privilege tier.
 */
public class UIPlayerBehaviorList extends UIList<PlayerRecord>
{
    public static final int ROW_HEIGHT = 22;

    private final Runnable onActionDispatched;

    public UIPlayerBehaviorList(Consumer<List<PlayerRecord>> callback, Runnable onActionDispatched)
    {
        super(callback);

        this.onActionDispatched = onActionDispatched;
        this.scroll.scrollItemSize = ROW_HEIGHT;
        this.context((menu) ->
        {
            PlayerRecord selected = this.getCurrentFirst();

            if (selected == null || selected.id == null || selected.groupHeader)
            {
                return;
            }

            this.fillPlayerContextMenu(menu, selected);
        });
    }

    public void rebuild(List<PlayerRecord> players, UUID previousSelectedId, boolean selectAllFallback)
    {
        List<PlayerRecord> sorted = new ArrayList<>();

        if (players != null)
        {
            sorted.addAll(players);
        }

        sorted.sort(Comparator
            .comparingInt((PlayerRecord r) -> -r.bbsLevel)
            .thenComparing((PlayerRecord r) -> !r.online)
            .thenComparing((PlayerRecord r) -> r.name == null ? "" : r.name.toLowerCase()));

        List<PlayerRecord> rows = new ArrayList<>();
        PlayerRecord allEntry = new PlayerRecord();

        allEntry.id = null;
        allEntry.name = UIKeys.COLLAB_BEHAVIORS_ALL_PLAYERS.get();
        rows.add(allEntry);

        int lastLevel = Integer.MIN_VALUE;

        for (PlayerRecord player : sorted)
        {
            if (player.bbsLevel != lastLevel)
            {
                PlayerRecord header = new PlayerRecord();

                header.groupHeader = true;
                header.bbsLevel = player.bbsLevel;
                rows.add(header);
                lastLevel = player.bbsLevel;
            }

            rows.add(player);
        }

        this.list.clear();
        this.list.addAll(rows);
        this.update();

        int indexToSelect = -1;

        if (previousSelectedId != null)
        {
            for (int i = 0; i < this.list.size(); i++)
            {
                PlayerRecord item = this.list.get(i);

                if (!item.groupHeader && previousSelectedId.equals(item.id))
                {
                    indexToSelect = i;

                    break;
                }
            }
        }

        if (indexToSelect < 0 && selectAllFallback && !this.list.isEmpty())
        {
            indexToSelect = 0;
        }

        if (indexToSelect >= 0)
        {
            this.setIndex(indexToSelect);
        }
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context) && (context.mouseButton == 0 || context.mouseButton == 1))
        {
            int index = this.scroll.getIndex(context.mouseX, context.mouseY);

            if (index >= 0 && index < this.list.size() && this.list.get(index).groupHeader)
            {
                return true;
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected void renderElementPart(UIContext context, PlayerRecord element, int i, int x, int y, boolean hover, boolean selected)
    {
        int w = this.area.w;

        if (element.groupHeader)
        {
            context.batcher.box(x, y + 1, x + w, y + ROW_HEIGHT - 1, Colors.A25);

            String label = groupLabel(element.bbsLevel).get();
            int textY = y + (ROW_HEIGHT - context.batcher.getFont().getHeight()) / 2;

            context.batcher.textShadow(label, x + 6, textY, Colors.LIGHTEST_GRAY);

            return;
        }

        if (element.id == null)
        {
            context.batcher.icon(Icons.GLOBE, x + 4, y + 3);

            int textY = y + (ROW_HEIGHT - context.batcher.getFont().getHeight()) / 2;

            context.batcher.textShadow(UIKeys.COLLAB_BEHAVIORS_ALL_PLAYERS.get(), x + 24, textY, Colors.WHITE);

            return;
        }

        int dotColor = element.online ? 0xFF4CAF50 : 0xFF888888;

        context.batcher.box(x + 3, y + ROW_HEIGHT / 2 - 2, x + 7, y + ROW_HEIGHT / 2 + 2, dotColor);
        UIPlayerFaceRenderer.draw(context.batcher, element.name, element.id, x + 10, y + 4, 14);

        StringBuilder label = new StringBuilder(element.name == null || element.name.isEmpty() ? element.id.toString() : element.name);

        if (element.op)
        {
            label.append(" [OP]");
        }

        if (!element.online)
        {
            label.append(' ').append(UIKeys.COLLAB_BEHAVIORS_OFFLINE.get());
        }

        int textY = y + (ROW_HEIGHT - context.batcher.getFont().getHeight()) / 2;
        int color = element.online ? Colors.WHITE : Colors.GRAY;

        context.batcher.textShadow(label.toString(), x + 28, textY, color);
    }

    private void fillPlayerContextMenu(ContextMenuManager menu, PlayerRecord target)
    {
        boolean isOperator = CollabBehaviorClient.isOperator();
        boolean isManager = CollabBehaviorClient.isManager();

        if (isOperator)
        {
            menu.action(
                target.op ? Icons.REMOVE : Icons.CHECKMARK,
                target.op ? UIKeys.COLLAB_BEHAVIORS_CONTEXT_REMOVE_OP : UIKeys.COLLAB_BEHAVIORS_CONTEXT_MAKE_OP,
                () ->
                {
                    CollabBehaviorClientNetwork.sendSetOperator(target.id, !target.op);
                    target.op = !target.op;

                    if (this.onActionDispatched != null)
                    {
                        this.onActionDispatched.run();
                    }
                }
            );
        }

        if (isManager)
        {
            menu.action(Icons.GEAR, UIKeys.COLLAB_BBSOP_CONTEXT_LEVEL_MENU, () -> this.openLevelMenu(target));

            if (target.bbsLevel == BbsOpStore.LEVEL_EDITOR)
            {
                menu.action(Icons.PROPERTIES, UIKeys.COLLAB_BBSOP_CONTEXT_DOMAIN_MENU, () ->
                {
                    UISimpleContextMenu domainMenu = UIDomainMenuWithRecord.build(target, this.onActionDispatched);

                    if (domainMenu != null && this.getContext() != null)
                    {
                        this.getContext().replaceContextMenu(domainMenu);
                    }
                });
            }

            menu.action(Icons.TRASH, UIKeys.COLLAB_BEHAVIORS_CONTEXT_REMOVE_LOGS, Colors.NEGATIVE, () -> this.openRemoveLogsMenu(target));
        }
    }

    private void openLevelMenu(PlayerRecord target)
    {
        if (this.getContext() == null)
        {
            return;
        }

        this.getContext().replaceContextMenu((sub) ->
        {
            this.addLevelAction(sub, target, BbsOpStore.LEVEL_VIEW_ONLY, UIKeys.COLLAB_BBSOP_LEVEL_0);
            this.addLevelAction(sub, target, BbsOpStore.LEVEL_EDITOR, UIKeys.COLLAB_BBSOP_LEVEL_1);
            this.addLevelAction(sub, target, BbsOpStore.LEVEL_ADMIN, UIKeys.COLLAB_BBSOP_LEVEL_2);
        });
    }

    private void addLevelAction(ContextMenuManager sub, PlayerRecord target, int level, IKey label)
    {
        boolean active = target.bbsLevel == level;

        sub.action(active ? Icons.CHECKMARK : Icons.NONE, label, active ? BBSSettings.primaryColor(0) : 0, () ->
        {
            CollabPermissionClientNetwork.sendSetBbsOp(target.id, level);
            target.bbsLevel = level;

            if (this.onActionDispatched != null)
            {
                this.onActionDispatched.run();
            }
        });
    }

    private void openRemoveLogsMenu(PlayerRecord target)
    {
        if (this.getContext() == null)
        {
            return;
        }

        this.getContext().replaceContextMenu((confirmMenu) ->
        {
            confirmMenu.action(Icons.TRASH, UIKeys.COLLAB_BEHAVIORS_CONTEXT_REMOVE_LOGS_CONFIRM, Colors.NEGATIVE, () ->
            {
                CollabBehaviorClientNetwork.sendRemovePlayerLogs(target.id);

                if (this.onActionDispatched != null)
                {
                    this.onActionDispatched.run();
                }
            });
            confirmMenu.action(Icons.CLOSE, UIKeys.COLLAB_BEHAVIORS_CONTEXT_REMOVE_LOGS_CANCEL, () ->
            {});
        });
    }

    private static IKey groupLabel(int level)
    {
        if (level >= BbsOpStore.LEVEL_ADMIN)
        {
            return UIKeys.COLLAB_BBSOP_GROUP_2;
        }

        if (level == BbsOpStore.LEVEL_EDITOR)
        {
            return UIKeys.COLLAB_BBSOP_GROUP_1;
        }

        return UIKeys.COLLAB_BBSOP_GROUP_0;
    }
}
