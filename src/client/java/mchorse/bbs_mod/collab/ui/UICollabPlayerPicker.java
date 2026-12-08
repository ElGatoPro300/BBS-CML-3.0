package mchorse.bbs_mod.collab.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.locks.UIPlayerFaceRenderer;
import mchorse.bbs_mod.collab.utils.CollabPlayerCatalog;
import mchorse.bbs_mod.collab.utils.CollabPlayerCatalog.Entry;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Shared CML 3.0 multi-select player picker with live search, avatar rendering,
 * online/offline dot indicator, select-all/clear actions, and selection counter.
 */
public final class UICollabPlayerPicker extends UIElement
{
    private static final int TOP_BAR_H = 20;
    private static final int ROW_H = 26;

    public final UITextbox search;

    private final UIIcon selectAllButton;
    private final UIIcon clearButton;
    private final UIScrollView scroll;
    private final UILabel emptyLabel;
    private final UILabel countLabel;

    private final List<Entry> allEntries = new ArrayList<>();
    private final List<Entry> visibleEntries = new ArrayList<>();
    private final Set<UUID> selected = new LinkedHashSet<>();

    private Runnable onSelectionChanged;
    private IKey emptyKey = UIKeys.COLLAB_PLAYERS_EMPTY;

    public UICollabPlayerPicker(IKey emptyKey, Runnable onSelectionChanged)
    {
        super();

        if (emptyKey != null)
        {
            this.emptyKey = emptyKey;
        }

        this.onSelectionChanged = onSelectionChanged;

        this.search = new UITextbox(100, (t) -> this.rebuildRows());
        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.search.relative(this).xy(0, 0).w(1F, -46).h(TOP_BAR_H);

        this.selectAllButton = new UIIcon(Icons.CHECKMARK, (b) -> this.selectAllVisible());
        this.selectAllButton.tooltip(UIKeys.COLLAB_PLAYERS_SELECT_ALL, Direction.BOTTOM);
        this.selectAllButton.relative(this).x(1F, -42).y(0).wh(TOP_BAR_H, TOP_BAR_H);

        this.clearButton = new UIIcon(Icons.CLOSE, (b) -> this.clearSelection());
        this.clearButton.tooltip(UIKeys.COLLAB_PLAYERS_CLEAR, Direction.BOTTOM);
        this.clearButton.relative(this).x(1F, -20).y(0).wh(TOP_BAR_H, TOP_BAR_H);

        this.scroll = new UIScrollView();
        this.scroll.column(2).vertical().stretch().scroll().padding(4);
        this.scroll.relative(this).xy(0, TOP_BAR_H + 5).w(1F).h(1F, -(TOP_BAR_H + 21));

        this.emptyLabel = UI.label(this.emptyKey).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.scroll).xy(8, 0).w(1F, -16).h(1F);

        this.countLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.countLabel.relative(this).x(2).y(1F, -13).w(1F, -4).h(12);

        this.add(this.search, this.selectAllButton, this.clearButton, this.scroll, this.emptyLabel, this.countLabel);
        this.updateCountLabel();
    }

    public void setEntries(Collection<Entry> entries, Collection<UUID> preselected)
    {
        this.allEntries.clear();

        if (entries != null)
        {
            this.allEntries.addAll(entries);
        }

        this.selected.clear();

        if (preselected != null)
        {
            this.selected.addAll(preselected);
        }

        this.rebuildRows();
        this.notifyChanged();
    }

    public List<UUID> getSelectedIds()
    {
        return new ArrayList<>(this.selected);
    }

    public Map<UUID, String> getSelectedMap()
    {
        Map<UUID, String> names = new LinkedHashMap<>();

        for (Entry entry : this.allEntries)
        {
            if (this.selected.contains(entry.id))
            {
                names.put(entry.id, entry.name);
            }
        }

        return names;
    }

    public int getSelectedCount()
    {
        return CollabPlayerCatalog.countSelected(this.allEntries, this.selected);
    }

    @Override
    public void render(UIContext context)
    {
        UICollabChrome.renderPane(context, this.scroll.area);
        super.render(context);
    }

    private void rebuildRows()
    {
        this.visibleEntries.clear();
        this.visibleEntries.addAll(CollabPlayerCatalog.filterAndSort(this.allEntries, this.search.getText()));

        this.scroll.removeAll();

        for (Entry entry : this.visibleEntries)
        {
            this.scroll.add(new PlayerRow(entry));
        }

        this.emptyLabel.setVisible(this.visibleEntries.isEmpty());
        this.emptyLabel.label = this.allEntries.isEmpty() ? this.emptyKey : UIKeys.COLLAB_PLAYERS_NO_MATCH;
        this.scroll.resize();
        this.updateCountLabel();
    }

    private void selectAllVisible()
    {
        for (Entry entry : this.visibleEntries)
        {
            this.selected.add(entry.id);
        }

        this.updateCountLabel();
        this.notifyChanged();
    }

    private void clearSelection()
    {
        this.selected.clear();
        this.updateCountLabel();
        this.notifyChanged();
    }

    private void toggleSelection(UUID id)
    {
        if (this.selected.contains(id))
        {
            this.selected.remove(id);
        }
        else
        {
            this.selected.add(id);
        }

        this.updateCountLabel();
        this.notifyChanged();
    }

    private void updateCountLabel()
    {
        int count = this.getSelectedCount();

        this.countLabel.label = UIKeys.COLLAB_PLAYERS_SELECTED_COUNT.format(count, this.allEntries.size());
        this.selectAllButton.setEnabled(!this.visibleEntries.isEmpty());
        this.clearButton.setEnabled(count > 0);
    }

    private void notifyChanged()
    {
        if (this.onSelectionChanged != null)
        {
            this.onSelectionChanged.run();
        }
    }

    private final class PlayerRow extends UIElement
    {
        private final Entry entry;

        private PlayerRow(Entry entry)
        {
            this.entry = entry;
            this.h(ROW_H);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                UICollabPlayerPicker.this.toggleSelection(this.entry.id);

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean checked = UICollabPlayerPicker.this.selected.contains(this.entry.id);
            boolean hover = this.area.isInside(context);
            int primary = Colors.A100 | BBSSettings.primaryColor.get();

            if (checked)
            {
                this.area.render(context.batcher, Colors.setA(primary, 0.24F));
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.setA(primary, 0.7F));
            }
            else if (hover)
            {
                this.area.render(context.batcher, 0x26ffffff);
            }
            else
            {
                this.area.render(context.batcher, 0x18000000);
            }

            int checkX = this.area.x + 6;
            int checkY = this.area.my() - 6;

            context.batcher.box(checkX, checkY, checkX + 12, checkY + 12, checked ? primary : 0x55000000);
            context.batcher.outline(checkX, checkY, checkX + 12, checkY + 12, checked ? primary : Colors.A50);

            if (checked)
            {
                context.batcher.icon(Icons.CHECKMARK, Colors.WHITE, checkX - 2, checkY - 2);
            }

            int faceX = checkX + 18;
            int faceY = this.area.my() - 8;

            UIPlayerFaceRenderer.draw(context.batcher, this.entry.name, this.entry.id, faceX, faceY, 16);

            /* Online / Offline indicator dot */
            int dotColor = this.entry.online ? UICollabChrome.ONLINE_COLOR : UICollabChrome.OFFLINE_COLOR;

            context.batcher.box(faceX + 12, faceY + 12, faceX + 17, faceY + 17, 0xff0d1118);
            context.batcher.box(faceX + 13, faceY + 13, faceX + 16, faceY + 16, dotColor);

            FontRenderer font = context.batcher.getFont();
            String statusText = this.entry.detail.isEmpty()
                ? (this.entry.online ? UIKeys.COLLAB_PLAYER_ONLINE.get() : UIKeys.COLLAB_PLAYER_OFFLINE.get())
                : this.entry.detail;
            int statusW = font.getWidth(statusText);
            int nameX = faceX + 22;
            int maxNameW = Math.max(24, this.area.w - (nameX - this.area.x) - statusW - 14);
            int textY = this.area.my() - font.getHeight() / 2;

            context.batcher.textShadow(
                font.limitToWidth(this.entry.name, maxNameW),
                nameX,
                textY,
                this.entry.online ? Colors.WHITE : Colors.LIGHTER_GRAY
            );
            context.batcher.textShadow(
                statusText,
                this.area.ex() - statusW - 6,
                textY,
                this.entry.online ? UICollabChrome.ONLINE_COLOR : Colors.GRAY
            );
        }
    }
}
