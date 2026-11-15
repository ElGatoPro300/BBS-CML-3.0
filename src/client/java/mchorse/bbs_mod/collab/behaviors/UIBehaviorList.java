package mchorse.bbs_mod.collab.behaviors;

import mchorse.bbs_mod.collab.locks.UIPlayerFaceRenderer;
import mchorse.bbs_mod.collab.network.CollabAssetClientNetwork;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Filterable, sortable list of behavior audit log entries in the Server Behaviors panel.
 */
public class UIBehaviorList extends UIList<BehaviorEntry>
{
    public static final int ROW_HEIGHT = 28;
    private static final SimpleDateFormat TIME_FORMAT = new SimpleDateFormat("HH:mm:ss", Locale.ROOT);

    private boolean showPlayerNames = true;

    public UIBehaviorList(Consumer<List<BehaviorEntry>> callback)
    {
        super(callback);

        this.scroll.scrollItemSize = ROW_HEIGHT;
        this.context((menu) ->
        {
            if (!CollabBehaviorClient.isManager())
            {
                return;
            }

            BehaviorEntry entry = this.getCurrentFirst();

            if (entry == null || entry.type != BehaviorType.OTHER.id || entry.subType != BehaviorType.SUB_REQUEST_MODEL_DELETE)
            {
                return;
            }

            String status = entry.extra.get("status");

            if ("approved".equals(status) || "denied".equals(status))
            {
                return;
            }

            String target = entry.target == null ? "" : entry.target;

            menu.action(Icons.CHECKMARK, UIKeys.COLLAB_BEHAVIORS_CONTEXT_APPROVE_DELETE.format(target), Colors.POSITIVE, () ->
            {
                CollabAssetClientNetwork.sendModelDeleteDecision(entry.id, true);
                CollabBehaviorClient.requestRefresh(true);
            });
            menu.action(Icons.CLOSE, UIKeys.COLLAB_BEHAVIORS_CONTEXT_DENY_DELETE.format(target), Colors.NEGATIVE, () ->
            {
                CollabAssetClientNetwork.sendModelDeleteDecision(entry.id, false);
                CollabBehaviorClient.requestRefresh(true);
            });
        });
    }

    public void setEntries(List<BehaviorEntry> entries, UUID playerFilter, String search, BehaviorSort sort, long previousId)
    {
        this.showPlayerNames = playerFilter == null;

        String needle = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<BehaviorEntry> filtered = new ArrayList<>();

        if (entries != null)
        {
            for (BehaviorEntry entry : entries)
            {
                if (playerFilter != null && !playerFilter.equals(entry.playerId))
                {
                    continue;
                }

                if (!needle.isEmpty() && !matchesSearch(entry, needle))
                {
                    continue;
                }

                filtered.add(entry);
            }
        }

        if (sort != null)
        {
            filtered.sort(sort.comparator);
        }

        this.list.clear();
        this.list.addAll(filtered);
        this.update();

        if (previousId > 0L)
        {
            for (int i = 0; i < this.list.size(); i++)
            {
                if (this.list.get(i).id == previousId)
                {
                    this.setIndex(i);

                    return;
                }
            }
        }
    }

    @Override
    protected void renderElementPart(UIContext context, BehaviorEntry element, int i, int x, int y, boolean hover, boolean selected)
    {
        int accent = typeColor(element.type);
        Icon icon = typeIcon(element.type);

        context.batcher.box(x, y + 2, x + 2, y + ROW_HEIGHT - 2, accent);
        context.batcher.icon(icon, x + 6, y + 6);

        FontRenderer font = context.batcher.getFont();
        String time = formatClock(element.time);
        int timeWidth = font.getWidth(time);
        String title = formatDescription(element);

        if (element.occurrences.size() > 1)
        {
            title += " (x" + element.occurrences.size() + ")";
        }

        int titleX = x + 26;
        int maxTitleWidth = Math.max(40, this.area.w - 34 - timeWidth);

        context.batcher.textShadow(font.limitToWidth(title, maxTitleWidth), titleX, y + 4, Colors.WHITE);
        context.batcher.textShadow(time, x + this.area.w - timeWidth - 6, y + 4, Colors.LIGHTEST_GRAY);

        int subY = y + 16;

        if (this.showPlayerNames)
        {
            UIPlayerFaceRenderer.draw(context.batcher, element.playerName, element.playerId, titleX, subY - 1, 10);

            String player = element.playerName == null || element.playerName.isEmpty() ? "?" : element.playerName;

            context.batcher.textShadow(player, titleX + 13, subY, Colors.LIGHTEST_GRAY);
        }
        else if (element.target != null && !element.target.isEmpty())
        {
            context.batcher.textShadow(font.limitToWidth(element.target, Math.max(40, this.area.w - 34)), titleX, subY, Colors.LIGHTEST_GRAY);
        }

        if (element.type == BehaviorType.OTHER.id && element.subType == BehaviorType.SUB_REQUEST_MODEL_DELETE)
        {
            renderRequestStatus(context, element, x + this.area.w - 6, subY);
        }
    }

    public static String formatDescription(BehaviorEntry entry)
    {
        String target = entry.target == null ? "" : entry.target;

        if (entry.type == BehaviorType.EDIT.id)
        {
            if (entry.subType == BehaviorType.SUB_EDIT_FILM)
            {
                return UIKeys.COLLAB_BEHAVIORS_DESC_EDIT_FILM.format(target).get();
            }

            if (entry.subType == BehaviorType.SUB_EDIT_MODEL_BLOCK)
            {
                return UIKeys.COLLAB_BEHAVIORS_DESC_EDIT_MODEL_BLOCK.format(target).get();
            }

            if (entry.subType == BehaviorType.SUB_EDIT_MODEL)
            {
                return UIKeys.COLLAB_BEHAVIORS_DESC_EDIT_MODEL.format(target).get();
            }
        }
        else if (entry.type == BehaviorType.DOWNLOAD.id)
        {
            if (entry.subType == BehaviorType.SUB_DOWNLOAD_MODELS && entry.items.size() > 1)
            {
                return UIKeys.COLLAB_BEHAVIORS_DESC_DOWNLOAD_MULTI.format(entry.items.size()).get();
            }

            return UIKeys.COLLAB_BEHAVIORS_DESC_DOWNLOAD.format(target).get();
        }
        else if (entry.type == BehaviorType.UPLOAD.id)
        {
            if (entry.subType == BehaviorType.SUB_UPLOAD_MODELS && entry.items.size() > 1)
            {
                return UIKeys.COLLAB_BEHAVIORS_DESC_UPLOAD_MULTI.format(entry.items.size()).get();
            }

            return UIKeys.COLLAB_BEHAVIORS_DESC_UPLOAD.format(target).get();
        }
        else if (entry.type == BehaviorType.OTHER.id && entry.subType == BehaviorType.SUB_REQUEST_MODEL_DELETE)
        {
            return UIKeys.COLLAB_BEHAVIORS_DESC_REQUEST_MODEL_DELETE.format(target).get();
        }

        return UIKeys.COLLAB_BEHAVIORS_DESC_OTHER.get();
    }

    public static int typeColor(int type)
    {
        if (type == BehaviorType.EDIT.id)
        {
            return 0xFF42A5F5;
        }

        if (type == BehaviorType.DOWNLOAD.id)
        {
            return 0xFF66BB6A;
        }

        if (type == BehaviorType.UPLOAD.id)
        {
            return 0xFFFFA726;
        }

        return 0xFFAB47BC;
    }

    public static Icon typeIcon(int type)
    {
        if (type == BehaviorType.EDIT.id)
        {
            return Icons.EDIT;
        }

        if (type == BehaviorType.DOWNLOAD.id)
        {
            return Icons.DOWNLOAD;
        }

        if (type == BehaviorType.UPLOAD.id)
        {
            return Icons.UPLOAD;
        }

        return Icons.MORE;
    }

    private static synchronized String formatClock(long time)
    {
        return TIME_FORMAT.format(new Date(time));
    }

    private static void renderRequestStatus(UIContext context, BehaviorEntry entry, int rightX, int y)
    {
        String status = entry.extra.get("status");

        if (status == null || status.isEmpty())
        {
            return;
        }

        String text;
        int color;

        if ("approved".equals(status))
        {
            text = UIKeys.COLLAB_BEHAVIORS_STATUS_APPROVED.get();
            color = 0xFF66BB6A;
        }
        else if ("denied".equals(status))
        {
            text = UIKeys.COLLAB_BEHAVIORS_STATUS_DENIED.get();
            color = 0xFFEF5350;
        }
        else
        {
            text = UIKeys.COLLAB_BEHAVIORS_STATUS_PENDING.get();
            color = 0xFFFFCA28;
        }

        int width = context.batcher.getFont().getWidth(text);

        context.batcher.textShadow(text, rightX - width, y, color);
    }

    private static boolean matchesSearch(BehaviorEntry entry, String needle)
    {
        if (entry.playerName != null && entry.playerName.toLowerCase(Locale.ROOT).contains(needle))
        {
            return true;
        }

        if (entry.target != null && entry.target.toLowerCase(Locale.ROOT).contains(needle))
        {
            return true;
        }

        if (formatDescription(entry).toLowerCase(Locale.ROOT).contains(needle))
        {
            return true;
        }

        for (String item : entry.items)
        {
            if (item != null && item.toLowerCase(Locale.ROOT).contains(needle))
            {
                return true;
            }
        }

        return false;
    }
}
